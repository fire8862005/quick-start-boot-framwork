package org.dw.reliablemessage.transport.pulsar;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.pulsar.client.api.Consumer;
import org.apache.pulsar.client.api.Message;
import org.apache.pulsar.client.api.MessageId;
import org.apache.pulsar.client.api.PulsarClientException;
import org.apache.pulsar.client.api.Schema;
import org.apache.pulsar.client.api.SubscriptionType;
import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;
import org.dw.reliablemessage.core.transport.TransportAcknowledgment;
import org.dw.reliablemessage.core.transport.TransportConsumerPosition;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.core.transport.TransportSeekableConsumer;
import org.dw.reliablemessage.core.transport.TransportTopicPartition;
import org.dw.reliablemessage.pulsar.api.hook.PulsarConsumerBuilderAccess;
import org.dw.reliablemessage.pulsar.api.hook.PulsarConsumerBuilderHook;
import org.springframework.pulsar.core.ConsumerBuilderCustomizer;
import org.springframework.pulsar.core.PulsarConsumerFactory;

/**
 * Pulsar 消费绑定器。
 */
public class PulsarMessageTransportConsumerBinder implements MessageTransportConsumerBinder {

    private static final Pattern PARTITION_SUFFIX = Pattern.compile(".*-partition-(\\d+)$");

    private final PulsarConsumerFactory<String> consumerFactory;
    private final Duration pollTimeout;
    private final List<PulsarConsumerBuilderHook> hooks;

    public PulsarMessageTransportConsumerBinder(PulsarConsumerFactory<String> consumerFactory,
                                                Duration pollTimeout,
                                                List<PulsarConsumerBuilderHook> hooks) {
        this.consumerFactory = consumerFactory;
        this.pollTimeout = pollTimeout;
        this.hooks = hooks;
    }

    @Override
    public String provider() {
        return ReliableMessageProviders.PULSAR;
    }

    @Override
    public List<MessageTransportConsumerHandle> bind(ListenerRegistry registry,
                                                     MessageTransportBatchListener batchListener,
                                                     TransportConsumerRebalanceListener rebalanceListener) {
        List<MessageTransportConsumerHandle> handles = new ArrayList<>();
        for (RegisteredListener listener : registry.listeners()) {
            handles.add(new PulsarMessageTransportConsumerHandle(listener, batchListener, rebalanceListener));
        }
        return handles;
    }

    private final class PulsarMessageTransportConsumerHandle implements MessageTransportConsumerHandle {

        private final RegisteredListener listener;
        private final MessageTransportBatchListener batchListener;
        private final TransportConsumerRebalanceListener rebalanceListener;
        private final List<Consumer<String>> consumers = new CopyOnWriteArrayList<>();
        private final List<AtomicReference<TransportConsumerPosition>> positions = new CopyOnWriteArrayList<>();
        private final AtomicBoolean running = new AtomicBoolean(false);
        private final AtomicBoolean paused = new AtomicBoolean(false);
        private final AtomicReference<Throwable> fatalError = new AtomicReference<>();
        private final Object pauseMonitor = new Object();
        private ExecutorService executor;

        private PulsarMessageTransportConsumerHandle(RegisteredListener listener,
                                                     MessageTransportBatchListener batchListener,
                                                     TransportConsumerRebalanceListener rebalanceListener) {
            this.listener = listener;
            this.batchListener = batchListener;
            this.rebalanceListener = rebalanceListener;
        }

        @Override
        public synchronized void start() {
            if (running.get()) {
                return;
            }
            cleanupResources(false);
            fatalError.set(null);
            validateDefinition(listener.definition());
            running.set(true);
            paused.set(false);
            executor = createExecutor(listener.definition().getConcurrency());
            for (int index = 0; index < listener.definition().getConcurrency(); index++) {
                AtomicReference<TransportConsumerPosition> positionRef = new AtomicReference<>();
                Consumer<String> consumer = createConsumer(listener.definition());
                consumers.add(consumer);
                positions.add(positionRef);
                if (shouldUseFrameworkCursorRestore(listener.definition())) {
                    TransportTopicPartition topicPartition = new TransportTopicPartition(listener.definition().getTopic(), parsePartition(listener.definition().getTopic()));
                    rebalanceListener.onPartitionsAssigned(
                            new PulsarTransportSeekableConsumer(listener.definition().getId(), consumer, positionRef),
                            List.of(topicPartition),
                            listener.definition().getGroup()
                    );
                }
                executor.submit(() -> pollLoop(consumer, positionRef));
            }
        }

        @Override
        public synchronized void stop() {
            if (!running.get() && consumers.isEmpty() && executor == null) {
                return;
            }
            running.set(false);
            paused.set(false);
            synchronized (pauseMonitor) {
                pauseMonitor.notifyAll();
            }
            cleanupResources(true);
        }

        @Override
        public boolean isRunning() {
            return running.get() && fatalError.get() == null;
        }

        @Override
        public boolean supportsPauseResume() {
            return true;
        }

        @Override
        public synchronized void pause() {
            if (!running.get() || paused.get()) {
                return;
            }
            paused.set(true);
        }

        @Override
        public synchronized void resume() {
            if (!running.get() || !paused.get()) {
                return;
            }
            paused.set(false);
            synchronized (pauseMonitor) {
                pauseMonitor.notifyAll();
            }
        }

        @Override
        public boolean isPaused() {
            return paused.get();
        }

        private void pollLoop(Consumer<String> consumer, AtomicReference<TransportConsumerPosition> positionRef) {
            while (running.get()) {
                try {
                    waitIfPaused();
                    if (!running.get()) {
                        return;
                    }
                    Message<String> message = consumer.receive((int) pollTimeout.toMillis(), TimeUnit.MILLISECONDS);
                    if (message == null) {
                        continue;
                    }
                    String topic = message.getTopicName();
                    int partition = parsePartition(topic);
                    String cursor = serializeMessageId(message.getMessageId());
                    batchListener.onBatch(
                            listener,
                            new TransportMessageBatch(
                                    List.of(new TransportMessageRecord(
                                            topic,
                                            partition,
                                            null,
                                            cursor,
                                            message.getValue(),
                                            message.getProperties() == null ? Map.of() : Map.copyOf(message.getProperties())
                                    )),
                                    new PulsarTransportAcknowledgment(listener.definition().getId(), consumer, message, positionRef)
                            )
                    );
                } catch (Exception exception) {
                    if (!running.get()) {
                        return;
                    }
                    onFatalFailure(exception);
                    return;
                }
            }
        }

        private Consumer<String> createConsumer(ListenerDefinition definition) {
            List<ConsumerBuilderCustomizer<String>> customizers = hooks.stream()
                    .<ConsumerBuilderCustomizer<String>>map(hook -> builder ->
                            hook.customize(new DefaultPulsarConsumerBuilderAccess(builder, definition)))
                    .toList();
            List<ConsumerBuilderCustomizer<String>> frameworkCustomizers = new ArrayList<>(customizers);
            frameworkCustomizers.add(builder -> {
                // Hook 可以补充 builder 级横切能力，但订阅身份必须以框架解析结果为准。
                builder.topic(definition.getTopic())
                        .subscriptionName(definition.getGroup())
                        .subscriptionType(resolveSubscriptionType(definition));
            });
            return consumerFactory.createConsumer(
                    Schema.STRING,
                    List.of(definition.getTopic()),
                    definition.getGroup(),
                    Map.of(),
                    frameworkCustomizers
            );
        }

        private boolean shouldUseFrameworkCursorRestore(ListenerDefinition definition) {
            return definition.getConcurrency() == 1
                    && !SubscriptionType.Shared.name().equalsIgnoreCase(definition.getSubscriptionType())
                    && !SubscriptionType.Key_Shared.name().equalsIgnoreCase(definition.getSubscriptionType());
        }

        private SubscriptionType resolveSubscriptionType(ListenerDefinition definition) {
            String configuredType = definition.getSubscriptionType();
            if (configuredType == null || configuredType.isBlank()) {
                return SubscriptionType.Exclusive;
            }
            return switch (configuredType.trim().toUpperCase()) {
                case "EXCLUSIVE" -> SubscriptionType.Exclusive;
                case "SHARED" -> SubscriptionType.Shared;
                case "FAILOVER" -> SubscriptionType.Failover;
                case "KEY_SHARED" -> SubscriptionType.Key_Shared;
                default -> throw new ReliableMessageConfigurationException(
                        "未知的 Pulsar subscriptionType: " + configuredType,
                        null,
                        Map.of("listenerId", listener.definition().getId(), "subscriptionType", configuredType)
                );
            };
        }

        private void onFatalFailure(Exception exception) {
            fatalError.compareAndSet(null, exception);
            running.set(false);
            paused.set(false);
            synchronized (pauseMonitor) {
                pauseMonitor.notifyAll();
            }
            cleanupResources(false);
        }

        /**
         * Pulsar 没有像 Kafka container 那样的现成 pause/resume 句柄，
         * 这里采用“保留 consumer 与分配关系，只暂停继续 receive”的软暂停语义，
         * 这样 pause 期间在途业务处理仍可继续 ack，不会因为关闭 consumer 造成额外重复投递。
         */
        private void waitIfPaused() {
            while (running.get() && paused.get()) {
                synchronized (pauseMonitor) {
                    if (!running.get() || !paused.get()) {
                        return;
                    }
                    try {
                        pauseMonitor.wait(Math.max(50L, pollTimeout.toMillis()));
                    } catch (InterruptedException interruptedException) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }

        private ExecutorService createExecutor(int concurrency) {
            return new ThreadPoolExecutor(
                    concurrency,
                    concurrency,
                    60L,
                    TimeUnit.SECONDS,
                    new LinkedBlockingQueue<>(Math.max(1, concurrency)),
                    runnable -> {
                        Thread thread = new Thread(runnable, "reliable-message-pulsar-consumer");
                        thread.setDaemon(true);
                        return thread;
                    }
            );
        }

        private void cleanupResources(boolean awaitTermination) {
            for (int index = 0; index < consumers.size(); index++) {
                Consumer<String> consumer = consumers.get(index);
                AtomicReference<TransportConsumerPosition> positionRef = positions.get(index);
                if (awaitTermination && shouldUseFrameworkCursorRestore(listener.definition())) {
                    TransportTopicPartition topicPartition =
                            new TransportTopicPartition(listener.definition().getTopic(), parsePartition(listener.definition().getTopic()));
                    rebalanceListener.onPartitionsRevokedAfterCommit(
                            new PulsarTransportSeekableConsumer(listener.definition().getId(), consumer, positionRef),
                            List.of(topicPartition),
                            listener.definition().getGroup()
                    );
                }
                closeQuietly(consumer);
            }
            ExecutorService currentExecutor = executor;
            if (currentExecutor != null) {
                currentExecutor.shutdownNow();
                if (awaitTermination) {
                    try {
                        currentExecutor.awaitTermination(3, TimeUnit.SECONDS);
                    } catch (InterruptedException interruptedException) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
            consumers.clear();
            positions.clear();
            executor = null;
        }
    }

    private void validateDefinition(ListenerDefinition definition) {
        if (definition.getConcurrency() > 1
                && !"SHARED".equalsIgnoreCase(definition.getSubscriptionType())
                && !"KEY_SHARED".equalsIgnoreCase(definition.getSubscriptionType())) {
            throw new ReliableMessageConfigurationException("Pulsar 并发大于 1 时，subscriptionType 必须是 SHARED 或 KEY_SHARED");
        }
    }

    private int parsePartition(String topic) {
        Matcher matcher = PARTITION_SUFFIX.matcher(topic);
        if (matcher.matches()) {
            return Integer.parseInt(matcher.group(1));
        }
        return 0;
    }

    private String serializeMessageId(MessageId messageId) {
        return Base64.getEncoder().encodeToString(messageId.toByteArray());
    }

    private MessageId deserializeMessageId(String cursor) throws PulsarClientException {
        try {
            return MessageId.fromByteArray(Base64.getDecoder().decode(cursor.getBytes(StandardCharsets.UTF_8)));
        } catch (java.io.IOException exception) {
            throw new PulsarClientException(exception.getMessage(), exception);
        }
    }

    private void closeQuietly(Consumer<String> consumer) {
        try {
            consumer.close();
        } catch (Exception ignored) {
        }
    }

    private final class PulsarTransportAcknowledgment implements TransportAcknowledgment {

        private final String listenerId;
        private final Consumer<String> consumer;
        private final Message<String> message;
        private final AtomicReference<TransportConsumerPosition> positionRef;

        private PulsarTransportAcknowledgment(String listenerId,
                                              Consumer<String> consumer,
                                              Message<String> message,
                                              AtomicReference<TransportConsumerPosition> positionRef) {
            this.listenerId = listenerId;
            this.consumer = consumer;
            this.message = message;
            this.positionRef = positionRef;
        }

        @Override
        public void acknowledgeAll() {
            doAcknowledge();
        }

        private void doAcknowledge() {
            try {
                consumer.acknowledge(message);
                positionRef.set(new TransportConsumerPosition(null, serializeMessageId(message.getMessageId())));
            } catch (PulsarClientException exception) {
                throw new ReliableMessageConfigurationException("Pulsar acknowledge 失败", exception,
                        Map.of("listenerId", listenerId));
            }
        }
    }

    private final class PulsarTransportSeekableConsumer implements TransportSeekableConsumer {

        private final String listenerId;
        private final Consumer<String> consumer;
        private final AtomicReference<TransportConsumerPosition> positionRef;

        private PulsarTransportSeekableConsumer(String listenerId,
                                                Consumer<String> consumer,
                                                AtomicReference<TransportConsumerPosition> positionRef) {
            this.listenerId = listenerId;
            this.consumer = consumer;
            this.positionRef = positionRef;
        }

        @Override
        public void seek(TransportTopicPartition partition, TransportConsumerPosition position) {
            if (position == null || position.cursor() == null || position.cursor().isBlank()) {
                return;
            }
            try {
                consumer.seek(deserializeMessageId(position.cursor()));
                positionRef.set(position);
            } catch (PulsarClientException exception) {
                throw new ReliableMessageConfigurationException("Pulsar seek 失败", exception,
                        Map.of("listenerId", listenerId));
            }
        }

        @Override
        public TransportConsumerPosition position(TransportTopicPartition partition) {
            return positionRef.get();
        }
    }

    private record DefaultPulsarConsumerBuilderAccess(
            org.apache.pulsar.client.api.ConsumerBuilder<String> builder,
            ListenerDefinition definition
    ) implements PulsarConsumerBuilderAccess {
    }
}
