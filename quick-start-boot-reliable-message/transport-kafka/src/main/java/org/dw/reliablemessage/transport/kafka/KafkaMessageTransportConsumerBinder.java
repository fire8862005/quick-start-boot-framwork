package org.dw.reliablemessage.transport.kafka;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.TopicPartition;
import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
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
import org.dw.reliablemessage.kafka.api.hook.KafkaConsumerContainerHook;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.BatchAcknowledgingConsumerAwareMessageListener;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ConsumerAwareRebalanceListener;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.Acknowledgment;

/**
 * Kafka 消费绑定器。
 * <p>
 * Kafka 相关的容器创建、ack 转换和再均衡桥接都放在 transport 层，
 * core 层只消费统一的 batch/ack SPI。
 */
public class KafkaMessageTransportConsumerBinder implements MessageTransportConsumerBinder {

    private final ConsumerFactory<String, String> consumerFactory;
    private final Duration pollTimeout;
    private final List<KafkaConsumerContainerHook> hooks;

    public KafkaMessageTransportConsumerBinder(ConsumerFactory<String, String> consumerFactory,
                                              Duration pollTimeout,
                                              List<KafkaConsumerContainerHook> hooks) {
        this.consumerFactory = consumerFactory;
        this.pollTimeout = pollTimeout;
        this.hooks = hooks;
    }

    @Override
    public String provider() {
        return ReliableMessageProviders.KAFKA;
    }

    @Override
    public List<MessageTransportConsumerHandle> bind(ListenerRegistry registry,
                                                     MessageTransportBatchListener batchListener,
                                                     TransportConsumerRebalanceListener rebalanceListener) {
        List<MessageTransportConsumerHandle> handles = new ArrayList<>();
        for (RegisteredListener listener : registry.listeners()) {
            handles.add(new KafkaMessageTransportConsumerHandle(
                    createContainer(listener, batchListener, rebalanceListener)
            ));
        }
        return handles;
    }

    private ConcurrentMessageListenerContainer<String, String> createContainer(
            RegisteredListener registeredListener,
            MessageTransportBatchListener batchListener,
            TransportConsumerRebalanceListener rebalanceListener) {
        String topic = registeredListener.definition().getTopic();
        String group = registeredListener.definition().getGroup();
        ContainerProperties containerProperties = new ContainerProperties(registeredListener.definition().getTopic());
        containerProperties.setGroupId(group);
        String clientIdPrefix = registeredListener.definition().getClientIdPrefix();
        if (registeredListener.definition().getClientIdPrefix() != null
                && !registeredListener.definition().getClientIdPrefix().isBlank()) {
            containerProperties.setClientId(registeredListener.definition().getClientIdPrefix());
        }
        containerProperties.setPollTimeout(pollTimeout.toMillis());
        containerProperties.setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        containerProperties.setConsumerRebalanceListener(new KafkaTransportRebalanceListener(
                registeredListener.definition().getGroup(), rebalanceListener
        ));
        containerProperties.setMessageListener((BatchAcknowledgingConsumerAwareMessageListener<String, String>) (records, acknowledgment, consumer) -> {
            batchListener.onBatch(registeredListener, new TransportMessageBatch(
                    mapRecords(records),
                    new KafkaTransportAcknowledgment(acknowledgment)
            ));
        });

        ConcurrentMessageListenerContainer<String, String> container =
                new ConcurrentMessageListenerContainer<>(consumerFactory, containerProperties);
        container.setConcurrency(registeredListener.definition().getConcurrency());
        container.setBeanName("reliableMessageContainer-" + registeredListener.definition().getId());
        for (KafkaConsumerContainerHook hook : hooks) {
            hook.customize(container, registeredListener.definition());
        }
        validateContainerInvariants(container, topic, group, clientIdPrefix, registeredListener.definition().getConcurrency());
        return container;
    }

    private void validateContainerInvariants(ConcurrentMessageListenerContainer<String, String> container,
                                             String topic,
                                             String group,
                                             String clientIdPrefix,
                                             int concurrency) {
        ContainerProperties properties = container.getContainerProperties();
        if (properties.getTopics() == null
                || properties.getTopics().length != 1
                || !topic.equals(properties.getTopics()[0])) {
            throw new IllegalStateException("KafkaConsumerContainerHook 不允许修改监听 topic");
        }
        if (!group.equals(properties.getGroupId())) {
            throw new IllegalStateException("KafkaConsumerContainerHook 不允许修改 group");
        }
        String resolvedClientId = properties.getClientId() == null ? "" : properties.getClientId();
        String expectedClientId = clientIdPrefix == null ? "" : clientIdPrefix;
        if (!expectedClientId.equals(resolvedClientId)) {
            throw new IllegalStateException("KafkaConsumerContainerHook 不允许修改 clientIdPrefix");
        }
        if (container.getConcurrency() != concurrency) {
            throw new IllegalStateException("KafkaConsumerContainerHook 不允许修改 concurrency");
        }
        if (properties.getAckMode() != ContainerProperties.AckMode.MANUAL_IMMEDIATE) {
            throw new IllegalStateException("KafkaConsumerContainerHook 不允许修改 ackMode");
        }
        if (!(properties.getMessageListener() instanceof BatchAcknowledgingConsumerAwareMessageListener)) {
            throw new IllegalStateException("KafkaConsumerContainerHook 不允许替换框架消息监听器");
        }
        if (!(properties.getConsumerRebalanceListener() instanceof KafkaTransportRebalanceListener)) {
            throw new IllegalStateException("KafkaConsumerContainerHook 不允许替换框架再均衡监听器");
        }
    }

    private List<TransportMessageRecord> mapRecords(List<ConsumerRecord<String, String>> records) {
        List<TransportMessageRecord> mapped = new ArrayList<>(records.size());
        for (ConsumerRecord<String, String> record : records) {
            mapped.add(new TransportMessageRecord(
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    null,
                    record.value(),
                    mapAttributes(record)
            ));
        }
        return mapped;
    }

    private Map<String, String> mapAttributes(ConsumerRecord<String, String> record) {
        Map<String, String> attributes = new LinkedHashMap<>();
        for (Header header : record.headers()) {
            if (header == null || header.key() == null || header.key().isBlank() || header.value() == null) {
                continue;
            }
            attributes.put(header.key(), new String(header.value(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return attributes;
    }

    private static final class KafkaMessageTransportConsumerHandle implements MessageTransportConsumerHandle {

        private final MessageListenerContainer container;
        private volatile boolean paused;

        private KafkaMessageTransportConsumerHandle(MessageListenerContainer container) {
            this.container = container;
        }

        @Override
        public void start() {
            container.start();
            paused = false;
        }

        @Override
        public void stop() {
            container.stop();
            paused = false;
        }

        @Override
        public boolean isRunning() {
            return container.isRunning();
        }

        @Override
        public boolean supportsPauseResume() {
            return true;
        }

        @Override
        public void pause() {
            container.pause();
            paused = true;
        }

        @Override
        public void resume() {
            container.resume();
            paused = false;
        }

        @Override
        public boolean isPaused() {
            return paused;
        }
    }

    private static final class KafkaTransportAcknowledgment implements TransportAcknowledgment {

        private final Acknowledgment acknowledgment;

        private KafkaTransportAcknowledgment(Acknowledgment acknowledgment) {
            this.acknowledgment = acknowledgment;
        }

        @Override
        public void acknowledgeAll() {
            acknowledgment.acknowledge();
        }

        @Override
        public boolean supportsPrefixAcknowledge() {
            return true;
        }

        @Override
        public void acknowledgePrefix(int index) {
            acknowledgment.acknowledge(index);
        }
    }

    private static final class KafkaTransportSeekableConsumer implements TransportSeekableConsumer {

        private final Consumer<?, ?> consumer;

        private KafkaTransportSeekableConsumer(Consumer<?, ?> consumer) {
            this.consumer = consumer;
        }

        @Override
        public void seek(TransportTopicPartition partition, TransportConsumerPosition position) {
            if (position == null || position.offset() == null) {
                return;
            }
            consumer.seek(new TopicPartition(partition.topic(), partition.partition()), position.offset());
        }

        @Override
        public TransportConsumerPosition position(TransportTopicPartition partition) {
            return new TransportConsumerPosition(
                    consumer.position(new TopicPartition(partition.topic(), partition.partition())),
                    null
            );
        }
    }

    private static final class KafkaTransportRebalanceListener implements ConsumerAwareRebalanceListener {

        private final String groupId;
        private final TransportConsumerRebalanceListener delegate;

        private KafkaTransportRebalanceListener(String groupId,
                                               TransportConsumerRebalanceListener delegate) {
            this.groupId = groupId;
            this.delegate = delegate;
        }

        @Override
        public void onPartitionsAssigned(Consumer<?, ?> consumer, Collection<TopicPartition> partitions) {
            delegate.onPartitionsAssigned(new KafkaTransportSeekableConsumer(consumer),
                    partitions.stream().map(partition -> new TransportTopicPartition(partition.topic(), partition.partition())).toList(),
                    groupId);
        }

        @Override
        public void onPartitionsRevokedAfterCommit(Consumer<?, ?> consumer, Collection<TopicPartition> partitions) {
            delegate.onPartitionsRevokedAfterCommit(new KafkaTransportSeekableConsumer(consumer),
                    partitions.stream().map(partition -> new TransportTopicPartition(partition.topic(), partition.partition())).toList(),
                    groupId);
        }
    }
}
