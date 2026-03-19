package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.Set;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.exception.ReliableMessageDecodeException;
import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.BatchAcknowledgingConsumerAwareMessageListener;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ConsumerAwareRebalanceListener;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.Acknowledgment;

/**
 * 消费运行时编排器。
 */
public class ConsumerRuntimeOrchestrator {

    private final ConsumerFactory<String, String> consumerFactory;
    private final ConsumerStateStore consumerStateStore;
    private final ReliableMessageDigestGenerator digestGenerator;
    private final ReliableMessageRecordFactory recordFactory;
    private final ExecutorService businessExecutor;
    private final Duration defaultTimeout;
    private final long pollTimeoutMillis;
    private final int batchCommitSize;
    private final long stopAwaitMillis;
    private final List<ConcurrentMessageListenerContainer<String, String>> containers = new ArrayList<>();
    private final Set<CompletableFuture<?>> inFlightTasks = ConcurrentHashMap.newKeySet();
    private volatile boolean running;

    public ConsumerRuntimeOrchestrator(ConsumerFactory<String, String> consumerFactory,
                                       ConsumerStateStore consumerStateStore,
                                       ReliableMessageDigestGenerator digestGenerator,
                                       ReliableMessageRecordFactory recordFactory,
                                       ExecutorService businessExecutor,
                                       Duration defaultTimeout,
                                       Duration pollTimeout,
                                       int batchCommitSize) {
        this.consumerFactory = consumerFactory;
        this.consumerStateStore = consumerStateStore;
        this.digestGenerator = digestGenerator;
        this.recordFactory = recordFactory;
        this.businessExecutor = businessExecutor;
        this.defaultTimeout = defaultTimeout;
        this.pollTimeoutMillis = pollTimeout.toMillis();
        this.batchCommitSize = batchCommitSize <= 0 ? 1 : batchCommitSize;
        this.stopAwaitMillis = Math.max(defaultTimeout.toMillis(), TimeUnit.SECONDS.toMillis(10));
    }

    public synchronized void start(ListenerRegistry registry) {
        if (running) {
            return;
        }
        if (registry.listeners().isEmpty()) {
            return;
        }
        assertConsumerInfrastructureAvailable(registry);
        for (RegisteredListener listener : registry.listeners()) {
            containers.add(createContainer(listener));
        }
        containers.forEach(MessageListenerContainer::start);
        running = !containers.isEmpty();
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        containers.forEach(MessageListenerContainer::stop);
        waitForInFlightTasks();
        containers.clear();
        running = false;
    }

    public boolean isRunning() {
        return running;
    }

    private ConcurrentMessageListenerContainer<String, String> createContainer(RegisteredListener registeredListener) {
        ContainerProperties containerProperties = new ContainerProperties(registeredListener.definition().getTopic());
        containerProperties.setGroupId(registeredListener.definition().getGroup());
        containerProperties.setPollTimeout(pollTimeoutMillis);
        containerProperties.setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        containerProperties.setConsumerRebalanceListener(new ReliableConsumerRebalanceListener(
                registeredListener.definition().getGroup(), consumerStateStore, recordFactory));
        containerProperties.setMessageListener((BatchAcknowledgingConsumerAwareMessageListener<String, String>) (records, acknowledgment, consumer) -> {
            handleBatch(registeredListener, records, acknowledgment);
        });

        ConcurrentMessageListenerContainer<String, String> container =
                new ConcurrentMessageListenerContainer<>(consumerFactory, containerProperties);
        container.setConcurrency(registeredListener.definition().getConcurrency());
        container.setBeanName("reliableMessageContainer-" + registeredListener.definition().getId());
        return container;
    }

    private void handleBatch(RegisteredListener registeredListener, List<ConsumerRecord<String, String>> records,
                             Acknowledgment acknowledgment) {
        if (records == null || records.isEmpty()) {
            return;
        }
        // Spring Kafka 明确要求 batch 的 acknowledge(index) 必须在 listener 线程调用。
        // 这里让业务线程只负责处理消息并回传“完成索引”，真正的 ack/offset 提交仍由消费线程顺序执行，
        // 这样既保留消费线程与业务线程分离，也避免异步线程直接调用 acknowledgment 引发提交失效。
        BatchDispatchCoordinator dispatchCoordinator =
                new BatchDispatchCoordinator(registeredListener.definition().getGroup(), records, acknowledgment);
        LinkedBlockingQueue<Integer> completedIndexes = new LinkedBlockingQueue<>();
        for (int index = 0; index < records.size(); index++) {
            dispatchRecord(registeredListener, records.get(index), index, completedIndexes);
        }
        awaitBatchCompletion(records.size(), completedIndexes, dispatchCoordinator);
    }

    private void dispatchRecord(RegisteredListener registeredListener,
                                ConsumerRecord<String, String> record,
                                int index,
                                LinkedBlockingQueue<Integer> completedIndexes) {
        CompletableFuture<Void> future = CompletableFuture.runAsync(
                () -> processRecord(registeredListener, record),
                businessExecutor
        );
        inFlightTasks.add(future);
        future.whenComplete((unused, throwable) -> {
            inFlightTasks.remove(future);
            completedIndexes.offer(index);
        });
    }

    private void awaitBatchCompletion(int expectedRecords,
                                      LinkedBlockingQueue<Integer> completedIndexes,
                                      BatchDispatchCoordinator dispatchCoordinator) {
        int completedCount = 0;
        while (completedCount < expectedRecords) {
            try {
                Integer completedIndex = completedIndexes.poll(pollTimeoutMillis, TimeUnit.MILLISECONDS);
                if (completedIndex == null) {
                    continue;
                }
                dispatchCoordinator.markCompleted(completedIndex);
                completedCount++;
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void processRecord(RegisteredListener registeredListener, ConsumerRecord<String, String> record) {
        Instant begin = Instant.now();
        String code = "0";
        String result = "OK";
        org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage = null;
        try {
            decodedMessage = decodeMessage(registeredListener, record);
            if (consumerStateStore.isConsumed(decodedMessage.getDigest(), record.topic(), registeredListener.definition().getGroup())) {
                code = "reliable-message.duplicate";
                result = "消息已消费，忽略重复投递";
                return;
            }
            invokeBusinessHandler(registeredListener, decodedMessage);
            ConsumerMessageRecord consumerMessageRecord = recordFactory.buildConsumerMessageRecord(
                    decodedMessage, record.topic(), record.partition(), registeredListener.definition().getGroup(), record.offset());
            consumerStateStore.saveConsumerMessageRecord(consumerMessageRecord);
        } catch (ReliableMessageDecodeException decodeException) {
            code = decodeException.getCode();
            result = decodeException.getMessage();
        } catch (ReliableMessageHandleException handleException) {
            code = handleException.getCode();
            result = handleException.getMessage();
        } catch (Exception exception) {
            code = "reliable-message.consume";
            result = exception.getMessage();
        } finally {
            saveConsumerWorkRecord(registeredListener, record, decodedMessage, begin, code, result);
        }
    }

    private org.dw.reliablemessage.api.model.ReliableMessage<?> decodeMessage(RegisteredListener registeredListener,
                                                                              ConsumerRecord<String, String> record) {
        try {
            return digestGenerator.deserialize(record.value(), registeredListener.definition().getPayloadType());
        } catch (Exception exception) {
            throw new ReliableMessageDecodeException(
                    "反序列化消费消息失败",
                    exception,
                    Map.of(
                            "topic", record.topic(),
                            "partition", record.partition(),
                            "offset", record.offset(),
                            "listenerId", registeredListener.definition().getId()
                    )
            );
        }
    }

    private void invokeBusinessHandler(RegisteredListener registeredListener,
                                       org.dw.reliablemessage.api.model.ReliableMessage<?> message) {
        try {
            registeredListener.invoker().invoke(message);
        } catch (Exception exception) {
            throw new ReliableMessageHandleException(
                    "处理消费消息失败",
                    exception,
                    false,
                    Map.of(
                            "digest", message.getDigest(),
                            "topic", message.getTopic(),
                            "listenerId", registeredListener.definition().getId()
                    )
            );
        }
    }

    private void saveConsumerWorkRecord(RegisteredListener registeredListener,
                                        ConsumerRecord<String, String> record,
                                        org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
                                        Instant begin,
                                        String code,
                                        String result) {
        try {
            org.dw.reliablemessage.api.model.ReliableMessage<?> workMessage =
                    decodedMessage == null ? decodeMessage(registeredListener, record) : decodedMessage;
            ConsumerWorkRecord workRecord = recordFactory.buildConsumerWorkRecord(
                    workMessage,
                    record.topic(),
                    record.partition(),
                    registeredListener.definition().getGroup(),
                    record.offset(),
                    begin,
                    (int) Duration.between(begin, Instant.now()).toMillis(),
                    code,
                    result
            );
            consumerStateStore.saveConsumerWorkRecord(workRecord);
        } catch (Exception ignored) {
        }
    }

    private void saveOffsets(String group, Map<TopicPartition, Long> offsets) {
        offsets.forEach((topicPartition, offset) -> consumerStateStore.saveOffset(
                recordFactory.buildConsumerOffsetRecord(topicPartition.topic(), topicPartition.partition(), group, offset)
        ));
    }

    private void assertConsumerInfrastructureAvailable(ListenerRegistry registry) {
        if (consumerFactory == null) {
            throw new ReliableMessageConfigurationException("检测到 " + registry.size()
                    + " 个监听器定义，但未检测到 Kafka ConsumerFactory，请确认 consumer 配置是否完整");
        }
        if (consumerStateStore == null) {
            throw new ReliableMessageConfigurationException("检测到 " + registry.size()
                    + " 个监听器定义，但未检测到消费状态存储，请确认 MongoDB 配置是否完整");
        }
    }

    private void waitForInFlightTasks() {
        CompletableFuture<?>[] futures = inFlightTasks.toArray(CompletableFuture[]::new);
        if (futures.length == 0) {
            return;
        }
        try {
            CompletableFuture.allOf(futures).get(stopAwaitMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException timeoutException) {
            // 停机时尽力等待在途业务线程完成，超时后交给上层统一关停。
        } catch (Exception ignored) {
        }
    }

    private static final class ReliableConsumerRebalanceListener implements ConsumerAwareRebalanceListener {

        private final String groupId;
        private final ConsumerStateStore consumerStateStore;
        private final ReliableMessageRecordFactory recordFactory;

        private ReliableConsumerRebalanceListener(String groupId, ConsumerStateStore consumerStateStore,
                                                  ReliableMessageRecordFactory recordFactory) {
            this.groupId = groupId;
            this.consumerStateStore = consumerStateStore;
            this.recordFactory = recordFactory;
        }

        @Override
        public void onPartitionsAssigned(Consumer<?, ?> consumer, Collection<TopicPartition> partitions) {
            for (TopicPartition partition : partitions) {
                consumerStateStore.findOffset(partition.topic(), partition.partition(), groupId)
                        .ifPresent(offsetRecord -> consumer.seek(partition, offsetRecord.offset()));
            }
        }

        @Override
        public void onPartitionsRevokedAfterCommit(Consumer<?, ?> consumer, Collection<TopicPartition> partitions) {
            for (TopicPartition partition : partitions) {
                long position = consumer.position(partition);
                ConsumerOffsetRecord offsetRecord = recordFactory.buildConsumerOffsetRecord(
                        partition.topic(), partition.partition(), groupId, position);
                consumerStateStore.saveOffset(offsetRecord);
            }
        }
    }

    private final class BatchDispatchCoordinator {

        private final String groupId;
        private final List<ConsumerRecord<String, String>> records;
        private final Acknowledgment acknowledgment;
        private final boolean[] completed;
        private int nextReadyIndex;
        private int lastCommittedIndex = -1;

        private BatchDispatchCoordinator(String groupId,
                                         List<ConsumerRecord<String, String>> records,
                                         Acknowledgment acknowledgment) {
            this.groupId = groupId;
            this.records = records;
            this.acknowledgment = acknowledgment;
            this.completed = new boolean[records.size()];
        }

        private synchronized void markCompleted(int index) {
            completed[index] = true;
            commitContiguousOffsets();
        }

        private void commitContiguousOffsets() {
            while (nextReadyIndex < records.size() && completed[nextReadyIndex]) {
                nextReadyIndex++;
            }
            int readyCount = nextReadyIndex - lastCommittedIndex - 1;
            while (readyCount >= batchCommitSize) {
                int commitIndex = lastCommittedIndex + batchCommitSize;
                commitRange(lastCommittedIndex + 1, commitIndex);
                lastCommittedIndex = commitIndex;
                readyCount = nextReadyIndex - lastCommittedIndex - 1;
            }
            if (nextReadyIndex == records.size() && lastCommittedIndex < records.size() - 1) {
                int commitIndex = records.size() - 1;
                commitRange(lastCommittedIndex + 1, commitIndex);
                lastCommittedIndex = commitIndex;
            }
        }

        private void commitRange(int fromIndex, int toIndex) {
            Map<TopicPartition, Long> offsets = new LinkedHashMap<>();
            for (int index = fromIndex; index <= toIndex; index++) {
                ConsumerRecord<String, String> record = records.get(index);
                offsets.put(new TopicPartition(record.topic(), record.partition()), record.offset() + 1);
            }
            if (toIndex >= records.size() - 1) {
                acknowledgment.acknowledge();
            } else {
                acknowledgment.acknowledge(toIndex);
            }
            saveOffsets(groupId, offsets);
        }
    }
}
