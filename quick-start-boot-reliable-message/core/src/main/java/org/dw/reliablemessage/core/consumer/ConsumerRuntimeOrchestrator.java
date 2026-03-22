package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.exception.ReliableMessageDecodeException;
import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.listener.ListenerMode;
import org.dw.reliablemessage.api.observability.ReliableMessageConsumeObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.support.ReliableMessageProviderDetector;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.support.ReliableMessageTraceEventLogger;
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

/**
 * 消费运行时编排器。
 */
public class ConsumerRuntimeOrchestrator {

    private final MessageTransportConsumerBinder consumerBinder;
    private final ConsumerStateStore consumerStateStore;
    private final ReliableMessageDigestGenerator digestGenerator;
    private final ReliableMessageRecordFactory recordFactory;
    private final ExecutorService businessExecutor;
    private final Duration defaultTimeout;
    private final long pollTimeoutMillis;
    private final int batchCommitSize;
    private final long stopAwaitMillis;
    private final ReliableMessageObservationCollector observationCollector;
    private final ReliableMessageTraceContextBridge traceContextBridge;
    private final List<MessageTransportConsumerHandle> containers = new ArrayList<>();
    private final Set<CompletableFuture<?>> inFlightTasks = ConcurrentHashMap.newKeySet();
    private volatile boolean running;

    public ConsumerRuntimeOrchestrator(MessageTransportConsumerBinder consumerBinder,
                                       ConsumerStateStore consumerStateStore,
                                       ReliableMessageDigestGenerator digestGenerator,
                                       ReliableMessageRecordFactory recordFactory,
                                       ExecutorService businessExecutor,
                                       Duration defaultTimeout,
                                       Duration pollTimeout,
                                       int batchCommitSize,
                                       ReliableMessageObservationCollector observationCollector,
                                       ReliableMessageTraceContextBridge traceContextBridge) {
        this.consumerBinder = consumerBinder;
        this.consumerStateStore = consumerStateStore;
        this.digestGenerator = digestGenerator;
        this.recordFactory = recordFactory;
        this.businessExecutor = businessExecutor;
        this.defaultTimeout = defaultTimeout;
        this.pollTimeoutMillis = pollTimeout.toMillis();
        this.batchCommitSize = batchCommitSize <= 0 ? 1 : batchCommitSize;
        this.stopAwaitMillis = Math.max(defaultTimeout.toMillis(), TimeUnit.SECONDS.toMillis(10));
        this.observationCollector = observationCollector == null
                ? ReliableMessageObservationCollector.NO_OP
                : observationCollector;
        this.traceContextBridge = traceContextBridge == null
                ? ReliableMessageTraceContextBridge.NO_OP
                : traceContextBridge;
    }

    public synchronized void start(ListenerRegistry registry) {
        if (running) {
            return;
        }
        if (registry.listeners().isEmpty()) {
            return;
        }
        assertConsumerInfrastructureAvailable(registry);
        containers.addAll(consumerBinder.bind(registry, this::handleBatch,
                new ReliableConsumerRebalanceListener(consumerStateStore, recordFactory)));
        containers.forEach(MessageTransportConsumerHandle::start);
        running = !containers.isEmpty();
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        containers.forEach(MessageTransportConsumerHandle::stop);
        waitForInFlightTasks();
        containers.clear();
        running = false;
    }

    public boolean isRunning() {
        return running && !containers.isEmpty() && containers.stream().allMatch(MessageTransportConsumerHandle::isRunning);
    }

    public int getInFlightTaskCount() {
        return inFlightTasks.size();
    }

    private void handleBatch(RegisteredListener registeredListener, TransportMessageBatch batch) {
        List<TransportMessageRecord> records = batch.records();
        if (records == null || records.isEmpty()) {
            return;
        }
        // 真正的 ack/offset 提交必须留在消费线程执行，
        // 业务线程只回传“该索引已处理完成”，由这里统一做连续区间提交。
        BatchDispatchCoordinator dispatchCoordinator =
                new BatchDispatchCoordinator(registeredListener, records, batch.acknowledgment());
        LinkedBlockingQueue<Integer> completedIndexes = new LinkedBlockingQueue<>();
        for (int index = 0; index < records.size(); index++) {
            dispatchRecord(registeredListener, records.get(index), index, completedIndexes);
        }
        awaitBatchCompletion(records.size(), completedIndexes, dispatchCoordinator);
    }

    private void dispatchRecord(RegisteredListener registeredListener,
                                TransportMessageRecord record,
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

    private void processRecord(RegisteredListener registeredListener, TransportMessageRecord record) {
        Instant begin = Instant.now();
        String code = "0";
        String result = "OK";
        org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage = null;
        try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge.openScope(record.attributes())) {
            ReliableMessageConsumeObservationContext observationContext = new ReliableMessageConsumeObservationContext(
                    registeredListener.definition().getMode() == ListenerMode.ANNOTATED_METHOD ? "annotated" : "handler",
                    ReliableMessageProviderDetector.detect(record.topic(), registeredListener.definition().getSubscriptionType()),
                    registeredListener.definition().getSubscription(),
                    registeredListener.definition().getId(),
                    record.topic(),
                    registeredListener.definition().getGroup()
            );
            ReliableMessageObservationHandle observationHandle = observationCollector.startConsume(observationContext);
            try {
                ReliableMessageTraceEventLogger.info("rm.consume.received",
                        buildReceiveFields(registeredListener, record, "0", "received"),
                        "可靠消息已收到，等待解码处理");
                decodedMessage = decodeMessage(registeredListener, record);
                observationHandle.enrichMessage(decodedMessage);
                try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                    if (consumerStateStore.isConsumed(decodedMessage.getDigest(), record.topic(), registeredListener.definition().getGroup())) {
                        code = "reliable-message.duplicate";
                        result = "消息已消费，忽略重复投递";
                        ReliableMessageTraceEventLogger.warn("rm.consume.duplicate",
                                buildMessageFields(registeredListener, record, decodedMessage, code, result),
                                "可靠消息命中重复消费");
                        return;
                    }
                    invokeBusinessHandler(registeredListener, decodedMessage);
                    ConsumerMessageRecord consumerMessageRecord = recordFactory.buildConsumerMessageRecord(
                            decodedMessage, record.topic(), record.partition(), registeredListener.definition().getGroup(), record.offset());
                    consumerStateStore.saveConsumerMessageRecord(consumerMessageRecord);
                    ReliableMessageTraceEventLogger.info("rm.consume.handle_success",
                            buildMessageFields(registeredListener, record, decodedMessage, "0", "success"),
                            "可靠消息消费处理成功");
                }
            } catch (ReliableMessageDecodeException decodeException) {
                code = decodeException.getCode();
                result = decodeException.getMessage();
                ReliableMessageTraceEventLogger.error("rm.consume.decode_fail",
                        buildReceiveFields(registeredListener, record, code, result),
                        "可靠消息解码失败",
                        decodeException);
            } catch (ReliableMessageHandleException handleException) {
                code = handleException.getCode();
                result = handleException.getMessage();
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        buildMessageFields(registeredListener, record, decodedMessage, code, result),
                        "可靠消息业务处理失败",
                        handleException);
            } catch (Exception exception) {
                code = "reliable-message.consume";
                result = exception.getMessage();
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        buildMessageFields(registeredListener, record, decodedMessage, code, result),
                        "可靠消息消费链路失败",
                        exception);
            } finally {
                try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                    observationHandle.stop(resolveConsumeResult(code), code, "0".equals(code) ? null : new IllegalStateException(result));
                }
                saveConsumerWorkRecord(registeredListener, record, decodedMessage, begin, code, result);
            }
        }
    }

    private org.dw.reliablemessage.api.model.ReliableMessage<?> decodeMessage(RegisteredListener registeredListener,
                                                                              TransportMessageRecord record) {
        try {
            return digestGenerator.deserialize(record.payload(), registeredListener.definition().getPayloadType());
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
                                        TransportMessageRecord record,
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

    private void saveOffsets(String group, Map<TransportTopicPartition, TransportConsumerPosition> offsets) {
        offsets.forEach((topicPartition, position) -> consumerStateStore.saveOffset(
                recordFactory.buildConsumerOffsetRecord(
                        topicPartition.topic(),
                        topicPartition.partition(),
                        group,
                        position == null ? null : position.offset(),
                        position == null ? null : position.cursor()
                )
        ));
    }

    private void assertConsumerInfrastructureAvailable(ListenerRegistry registry) {
        if (consumerBinder == null) {
            throw new ReliableMessageConfigurationException("检测到 " + registry.size()
                    + " 个监听器定义，但未检测到消费传输绑定器，请确认是否已接入 MQ consumer transport");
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

    private String resolveConsumeResult(String code) {
        if ("0".equals(code)) {
            return "success";
        }
        if ("reliable-message.duplicate".equals(code)) {
            return "duplicate";
        }
        if ("reliable-message.decode".equals(code)) {
            return "decode_fail";
        }
        if ("reliable-message.handle".equals(code)) {
            return "handle_fail";
        }
        return "consume_fail";
    }

    private static final class ReliableConsumerRebalanceListener implements TransportConsumerRebalanceListener {

        private final ConsumerStateStore consumerStateStore;
        private final ReliableMessageRecordFactory recordFactory;

        private ReliableConsumerRebalanceListener(ConsumerStateStore consumerStateStore,
                                                  ReliableMessageRecordFactory recordFactory) {
            this.consumerStateStore = consumerStateStore;
            this.recordFactory = recordFactory;
        }

        @Override
        public void onPartitionsAssigned(TransportSeekableConsumer consumer,
                                         Collection<TransportTopicPartition> partitions,
                                         String groupId) {
            for (TransportTopicPartition partition : partitions) {
                consumerStateStore.findOffset(partition.topic(), partition.partition(), groupId)
                        .ifPresent(offsetRecord -> consumer.seek(partition,
                                new TransportConsumerPosition(offsetRecord.offset(), offsetRecord.cursor())));
            }
        }

        @Override
        public void onPartitionsRevokedAfterCommit(TransportSeekableConsumer consumer,
                                                   Collection<TransportTopicPartition> partitions,
                                                   String groupId) {
            for (TransportTopicPartition partition : partitions) {
                TransportConsumerPosition position = consumer.position(partition);
                ConsumerOffsetRecord offsetRecord = recordFactory.buildConsumerOffsetRecord(
                        partition.topic(), partition.partition(), groupId,
                        position == null ? null : position.offset(),
                        position == null ? null : position.cursor()
                );
                consumerStateStore.saveOffset(offsetRecord);
            }
        }
    }

    private final class BatchDispatchCoordinator {

        private final RegisteredListener registeredListener;
        private final String groupId;
        private final List<TransportMessageRecord> records;
        private final TransportAcknowledgment acknowledgment;
        private final boolean[] completed;
        private int nextReadyIndex;
        private int lastCommittedIndex = -1;

        private BatchDispatchCoordinator(RegisteredListener registeredListener,
                                         List<TransportMessageRecord> records,
                                         TransportAcknowledgment acknowledgment) {
            this.registeredListener = registeredListener;
            this.groupId = registeredListener.definition().getGroup();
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
            Map<TransportTopicPartition, TransportConsumerPosition> offsets = new LinkedHashMap<>();
            List<TransportMessageRecord> committedRecords = new ArrayList<>();
            for (int index = fromIndex; index <= toIndex; index++) {
                TransportMessageRecord record = records.get(index);
                offsets.put(
                        new TransportTopicPartition(record.topic(), record.partition()),
                        new TransportConsumerPosition(record.offset() == null ? null : record.offset() + 1, record.cursor())
                );
                committedRecords.add(record);
            }
            if (toIndex >= records.size() - 1) {
                acknowledgment.acknowledge();
            } else {
                acknowledgment.acknowledge(toIndex);
            }
            saveOffsets(groupId, offsets);
            // 只有当 transport ack 和框架 offset 持久化都成功后，才输出 committed 事件，
            // 避免观测平台出现“日志说已提交，但实际提交失败”的假阳性。
            for (TransportMessageRecord record : committedRecords) {
                try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge.openScope(record.attributes())) {
                    ReliableMessageTraceEventLogger.info("rm.consume.ack_committed",
                            buildAckFields(record, groupId),
                            "可靠消息消费 ack/offset 已提交");
                }
            }
        }

        private Map<String, String> buildAckFields(TransportMessageRecord record, String groupId) {
            Map<String, String> fields = new LinkedHashMap<>();
            Map<String, String> attributes = record.attributes() == null ? Map.of() : record.attributes();
            fields.put(ReliableMessageTraceLogKeys.PROVIDER, ReliableMessageProviderDetector.detect(record.topic(), registeredListener.definition().getSubscriptionType()));
            fields.put(ReliableMessageTraceLogKeys.TOPIC, record.topic());
            fields.put(ReliableMessageTraceLogKeys.GROUP, groupId);
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(record.partition()));
            if (record.offset() != null) {
                fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(record.offset()));
            }
            if (record.cursor() != null) {
                fields.put(ReliableMessageTraceLogKeys.CURSOR, record.cursor());
            }
            copyIfPresent(attributes, fields, "x-reliable-message-digest", ReliableMessageTraceLogKeys.DIGEST);
            copyIfPresent(attributes, fields, "x-reliable-message-message-key", ReliableMessageTraceLogKeys.MESSAGE_KEY);
            copyIfPresent(attributes, fields, "x-reliable-message-type", ReliableMessageTraceLogKeys.TYPE);
            copyIfPresent(attributes, fields, "x-reliable-message-subtype", ReliableMessageTraceLogKeys.SUBTYPE);
            fields.put(ReliableMessageTraceLogKeys.CODE, "0");
            fields.put(ReliableMessageTraceLogKeys.RESULT, "ack");
            return fields;
        }
    }

    private Map<String, String> buildReceiveFields(RegisteredListener registeredListener,
                                                   TransportMessageRecord record,
                                                   String code,
                                                   String result) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER, ReliableMessageProviderDetector.detect(record.topic(), registeredListener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, record.topic());
        fields.put(ReliableMessageTraceLogKeys.SUBSCRIPTION, registeredListener.definition().getSubscription());
        fields.put(ReliableMessageTraceLogKeys.LISTENER_ID, registeredListener.definition().getId());
        fields.put(ReliableMessageTraceLogKeys.GROUP, registeredListener.definition().getGroup());
        fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(record.partition()));
        if (record.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(record.offset()));
        }
        if (record.cursor() != null) {
            fields.put(ReliableMessageTraceLogKeys.CURSOR, record.cursor());
        }
        Map<String, String> attributes = record.attributes() == null ? Map.of() : record.attributes();
        copyIfPresent(attributes, fields, "x-reliable-message-digest", ReliableMessageTraceLogKeys.DIGEST);
        copyIfPresent(attributes, fields, "x-reliable-message-message-key", ReliableMessageTraceLogKeys.MESSAGE_KEY);
        copyIfPresent(attributes, fields, "x-reliable-message-type", ReliableMessageTraceLogKeys.TYPE);
        copyIfPresent(attributes, fields, "x-reliable-message-subtype", ReliableMessageTraceLogKeys.SUBTYPE);
        fields.put(ReliableMessageTraceLogKeys.CODE, code);
        fields.put(ReliableMessageTraceLogKeys.RESULT, result);
        return fields;
    }

    private Map<String, String> buildMessageFields(RegisteredListener registeredListener,
                                                   TransportMessageRecord record,
                                                   org.dw.reliablemessage.api.model.ReliableMessage<?> message,
                                                   String code,
                                                   String result) {
        Map<String, String> fields = buildReceiveFields(registeredListener, record, code, result);
        if (message != null) {
            fields.put(ReliableMessageTraceLogKeys.DIGEST, message.getDigest());
            fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, message.getMessageKey());
            fields.put(ReliableMessageTraceLogKeys.TYPE, message.getType());
            fields.put(ReliableMessageTraceLogKeys.SUBTYPE, message.getSubtype());
        }
        return fields;
    }

    private static void copyIfPresent(Map<String, String> source, Map<String, String> target, String sourceKey, String targetKey) {
        String value = source.get(sourceKey);
        if (value != null && !value.isBlank()) {
            target.put(targetKey, value);
        }
    }
}
