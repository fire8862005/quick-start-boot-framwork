package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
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
    private final PartitionCommitGate partitionCommitGate = new PartitionCommitGate();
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
        // 业务线程回传“该索引的处理结果”，由这里统一做连续区间提交。
        BatchDispatchCoordinator dispatchCoordinator =
                new BatchDispatchCoordinator(registeredListener, records, batch.acknowledgment());
        LinkedBlockingQueue<RecordCompletion> completions = new LinkedBlockingQueue<>();
        for (int index = 0; index < records.size(); index++) {
            TransportMessageRecord record = records.get(index);
            if (partitionCommitGate.shouldBlockDispatch(registeredListener.definition().getGroup(), record)) {
                completions.offer(new RecordCompletion(index, null, RecordProcessResult.PREVIOUS_FAILURE_BLOCKED));
                continue;
            }
            dispatchRecord(registeredListener,
                    record,
                    partitionCommitGate.register(registeredListener.definition().getGroup(), record),
                    index,
                    completions);
        }
        awaitBatchCompletion(records.size(), completions, dispatchCoordinator);
    }

    private void dispatchRecord(RegisteredListener registeredListener,
                                TransportMessageRecord record,
                                RecordCommitToken commitToken,
                                int index,
                                LinkedBlockingQueue<RecordCompletion> completions) {
        CompletableFuture<RecordProcessResult> future = CompletableFuture.supplyAsync(
                () -> processRecord(registeredListener, record),
                businessExecutor
        );
        inFlightTasks.add(future);
        future.whenComplete((processResult, throwable) -> {
            inFlightTasks.remove(future);
            completions.offer(new RecordCompletion(
                    index,
                    commitToken,
                    throwable == null && processResult != null ? processResult : RecordProcessResult.CONSUME_FAIL
            ));
        });
    }

    private void awaitBatchCompletion(int expectedRecords,
                                      LinkedBlockingQueue<RecordCompletion> completions,
                                      BatchDispatchCoordinator dispatchCoordinator) {
        int completedCount = 0;
        while (completedCount < expectedRecords) {
            try {
                RecordCompletion completion = completions.poll(pollTimeoutMillis, TimeUnit.MILLISECONDS);
                if (completion == null) {
                    continue;
                }
                dispatchCoordinator.markCompleted(completion);
                completedCount++;
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private RecordProcessResult processRecord(RegisteredListener registeredListener, TransportMessageRecord record) {
        Instant begin = Instant.now();
        String code = "0";
        String result = "OK";
        org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage = null;
        RecordProcessResult processResult = RecordProcessResult.SUCCESS;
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
                    ConsumerMessageRecord candidateConsumerMessageRecord = recordFactory.buildConsumerMessageRecord(
                            decodedMessage, record.topic(), record.partition(), registeredListener.definition().getGroup(), record.offset());
                    ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(
                            candidateConsumerMessageRecord,
                            resolveClaimTimeout(registeredListener)
                    );
                    if (claimResult == ConsumerMessageClaimResult.ALREADY_CONSUMED) {
                        code = "reliable-message.duplicate";
                        result = "消息已消费，忽略重复投递";
                        processResult = RecordProcessResult.DUPLICATE;
                        ReliableMessageTraceEventLogger.warn("rm.consume.duplicate",
                                buildMessageFields(registeredListener, record, decodedMessage, code, result),
                                "可靠消息命中重复消费");
                        return processResult;
                    }
                    if (claimResult == ConsumerMessageClaimResult.IN_PROGRESS) {
                        code = "reliable-message.in_progress";
                        result = "消息仍在处理中，本次投递暂不放行提交";
                        processResult = RecordProcessResult.IN_PROGRESS;
                        ReliableMessageTraceEventLogger.warn("rm.consume.in_progress",
                                buildMessageFields(registeredListener, record, decodedMessage, code, result),
                                "可靠消息命中处理中 claim，本次投递保持阻断");
                        return processResult;
                    }
                    try {
                        invokeBusinessHandler(registeredListener, decodedMessage);
                        ReliableMessageTraceEventLogger.info("rm.consume.handle_success",
                                buildMessageFields(registeredListener, record, decodedMessage, "0", "success"),
                                "可靠消息消费处理成功");
                    } catch (Exception exception) {
                        markConsumerMessageFailed(candidateConsumerMessageRecord);
                        throw exception;
                    }
                    try {
                        consumerStateStore.markConsumerMessageConsumed(candidateConsumerMessageRecord.id());
                        processResult = RecordProcessResult.SUCCESS;
                    } catch (Exception exception) {
                        code = "reliable-message.consume-confirm";
                        result = "消费处理成功，但消费确认落库失败";
                        processResult = RecordProcessResult.CONFIRM_PENDING;
                        ReliableMessageTraceEventLogger.error("rm.consume.confirm_fail",
                                buildMessageFields(registeredListener, record, decodedMessage, code, result),
                                "可靠消息消费确认落库失败，主业务已执行成功",
                                exception);
                        return processResult;
                    }
                }
            } catch (ReliableMessageDecodeException decodeException) {
                code = decodeException.getCode();
                result = decodeException.getMessage();
                processResult = RecordProcessResult.DECODE_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.decode_fail",
                        buildReceiveFields(registeredListener, record, code, result),
                        "可靠消息解码失败",
                        decodeException);
            } catch (ReliableMessageHandleException handleException) {
                code = handleException.getCode();
                result = handleException.getMessage();
                processResult = RecordProcessResult.HANDLE_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        buildMessageFields(registeredListener, record, decodedMessage, code, result),
                        "可靠消息业务处理失败",
                        handleException);
            } catch (Exception exception) {
                code = "reliable-message.consume";
                result = exception.getMessage();
                processResult = RecordProcessResult.CONSUME_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        buildMessageFields(registeredListener, record, decodedMessage, code, result),
                        "可靠消息消费链路失败",
                        exception);
            } finally {
                try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                    observationHandle.stop(processResult.observationResult(), code, "0".equals(code) ? null : new IllegalStateException(result));
                }
                saveConsumerWorkRecord(registeredListener, record, decodedMessage, begin, code, result);
            }
        }
        return processResult;
    }

    private Duration resolveClaimTimeout(RegisteredListener registeredListener) {
        Duration timeout = registeredListener.definition().getTimeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return defaultTimeout;
        }
        return timeout;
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
            ConsumerWorkRecord workRecord;
            if (decodedMessage != null) {
                workRecord = recordFactory.buildConsumerWorkRecord(
                        decodedMessage,
                        record.topic(),
                        record.partition(),
                        registeredListener.definition().getGroup(),
                        record.offset(),
                        begin,
                        (int) Duration.between(begin, Instant.now()).toMillis(),
                        code,
                        result
                );
            } else {
                workRecord = recordFactory.buildRawConsumerWorkRecord(
                        record.topic(),
                        record.partition(),
                        registeredListener.definition().getGroup(),
                        record.offset(),
                        begin,
                        (int) Duration.between(begin, Instant.now()).toMillis(),
                        code,
                        result,
                        record.payload()
                );
            }
            consumerStateStore.saveConsumerWorkRecord(workRecord);
        } catch (Exception ignored) {
        }
    }

    private void markConsumerMessageFailed(ConsumerMessageRecord consumerMessageRecord) {
        if (consumerMessageRecord == null) {
            return;
        }
        consumerStateStore.markConsumerMessageFailed(consumerMessageRecord.id());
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
        private final RecordCommitDecision[] decisions;
        private int nextReadyIndex;
        private int lastCommittedIndex = -1;
        private int blockedIndexLogged = -1;

        private BatchDispatchCoordinator(RegisteredListener registeredListener,
                                         List<TransportMessageRecord> records,
                                         TransportAcknowledgment acknowledgment) {
            this.registeredListener = registeredListener;
            this.groupId = registeredListener.definition().getGroup();
            this.records = records;
            this.acknowledgment = acknowledgment;
            this.decisions = new RecordCommitDecision[records.size()];
        }

        private synchronized void markCompleted(RecordCompletion completion) {
            decisions[completion.index()] = partitionCommitGate.complete(completion.token(), completion.result());
            commitContiguousOffsets();
        }

        private void commitContiguousOffsets() {
            while (nextReadyIndex < records.size()) {
                RecordCommitDecision decision = decisions[nextReadyIndex];
                if (decision == null || !decision.commitEligible()) {
                    break;
                }
                nextReadyIndex++;
            }
            int readyCount = nextReadyIndex - lastCommittedIndex - 1;
            while (readyCount >= batchCommitSize) {
                int commitIndex = lastCommittedIndex + batchCommitSize;
                commitRange(lastCommittedIndex + 1, commitIndex);
                lastCommittedIndex = commitIndex;
                readyCount = nextReadyIndex - lastCommittedIndex - 1;
            }
            if (isBlockedAtFrontier()) {
                if (readyCount > 0) {
                    int commitIndex = nextReadyIndex - 1;
                    commitRange(lastCommittedIndex + 1, commitIndex);
                    lastCommittedIndex = commitIndex;
                }
                logBlockedRecord(nextReadyIndex);
                return;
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
            committedRecords.forEach(record -> partitionCommitGate.markCommitted(groupId, record));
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

        private boolean isBlockedAtFrontier() {
            return nextReadyIndex < decisions.length
                    && decisions[nextReadyIndex] != null
                    && !decisions[nextReadyIndex].commitEligible();
        }

        private void logBlockedRecord(int blockedIndex) {
            if (blockedIndex < 0 || blockedIndex >= records.size() || blockedIndex == blockedIndexLogged) {
                return;
            }
            TransportMessageRecord blockedRecord = records.get(blockedIndex);
            RecordCommitDecision blockedDecision = decisions[blockedIndex];
            RecordProcessResult blockedResult = blockedDecision == null
                    ? RecordProcessResult.CONSUME_FAIL
                    : blockedDecision.blockerResult();
            try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge.openScope(blockedRecord.attributes())) {
                ReliableMessageTraceEventLogger.warn("rm.consume.blocked",
                        buildBlockedFields(blockedRecord, groupId, blockedResult),
                        "可靠消息消费结果阻断了连续区间 ack 提交");
            }
            blockedIndexLogged = blockedIndex;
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

        private Map<String, String> buildBlockedFields(TransportMessageRecord record,
                                                       String groupId,
                                                       RecordProcessResult blockedResult) {
            Map<String, String> fields = buildAckFields(record, groupId);
            fields.put(ReliableMessageTraceLogKeys.CODE, blockedResult.code());
            fields.put(ReliableMessageTraceLogKeys.RESULT, "blocked-by-" + blockedResult.observationResult());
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

    private record RecordCompletion(int index, RecordCommitToken token, RecordProcessResult result) {
    }

    private record RecordCommitDecision(RecordProcessResult result,
                                        boolean commitEligible,
                                        RecordProcessResult blockerResult) {
    }

    private record RecordCommitToken(PartitionCommitKey partitionKey,
                                     TransportRecordPosition position,
                                     long sequence) {
    }

    private record PartitionCommitKey(String groupId, String topic, int partition) {
    }

    private record TransportRecordPosition(Long offset, String cursor) {

        private static TransportRecordPosition from(TransportMessageRecord record) {
            return new TransportRecordPosition(record.offset(), record.cursor());
        }
    }

    private static final class PartitionCommitGate {

        private final Map<PartitionCommitKey, PartitionCommitState> states = new ConcurrentHashMap<>();

        private boolean shouldBlockDispatch(String groupId, TransportMessageRecord record) {
            PartitionCommitState state = states.get(new PartitionCommitKey(groupId, record.topic(), record.partition()));
            return state != null && state.shouldBlockDispatch(TransportRecordPosition.from(record));
        }

        private RecordCommitToken register(String groupId, TransportMessageRecord record) {
            PartitionCommitKey partitionKey = new PartitionCommitKey(groupId, record.topic(), record.partition());
            return states.computeIfAbsent(partitionKey, unused -> new PartitionCommitState())
                    .register(partitionKey, TransportRecordPosition.from(record));
        }

        private RecordCommitDecision complete(RecordCommitToken token, RecordProcessResult result) {
            if (token == null) {
                return new RecordCommitDecision(result, false, result);
            }
            return states.computeIfAbsent(token.partitionKey(), unused -> new PartitionCommitState())
                    .complete(token.position(), token.sequence(), result);
        }

        private void markCommitted(String groupId, TransportMessageRecord record) {
            PartitionCommitKey partitionKey = new PartitionCommitKey(groupId, record.topic(), record.partition());
            PartitionCommitState state = states.get(partitionKey);
            if (state == null) {
                return;
            }
            if (state.markCommitted(TransportRecordPosition.from(record))) {
                states.remove(partitionKey, state);
            }
        }
    }

    /**
     * 以“同一分区首次被框架看到的顺序”维护未提交记录状态，
     * 这样跨 batch 也不会把后续成功记录提交到前面失败记录之后。
     */
    private static final class PartitionCommitState {

        private long nextSequence = 1L;
        private final Map<TransportRecordPosition, PositionState> positions = new HashMap<>();
        private final TreeMap<Long, PositionState> unresolvedBySequence = new TreeMap<>();

        private synchronized RecordCommitToken register(PartitionCommitKey partitionKey, TransportRecordPosition position) {
            PositionState state = positions.computeIfAbsent(position, unused -> new PositionState(nextSequence++));
            return new RecordCommitToken(partitionKey, position, state.sequence());
        }

        private synchronized boolean shouldBlockDispatch(TransportRecordPosition position) {
            if (unresolvedBySequence.isEmpty()) {
                return false;
            }
            PositionState existing = positions.get(position);
            long blockerSequence = unresolvedBySequence.firstKey();
            return existing == null || existing.sequence() != blockerSequence;
        }

        private synchronized RecordCommitDecision complete(TransportRecordPosition position,
                                                           long sequence,
                                                           RecordProcessResult result) {
            PositionState state = positions.computeIfAbsent(position, unused -> {
                nextSequence = Math.max(nextSequence, sequence + 1);
                return new PositionState(sequence);
            });
            if (state.lifecycle() == PositionLifecycle.UNRESOLVED_FAIL) {
                unresolvedBySequence.remove(state.sequence());
            }
            state.apply(result);
            if (state.lifecycle() == PositionLifecycle.UNRESOLVED_FAIL) {
                unresolvedBySequence.put(state.sequence(), state);
            }
            PositionState firstUnresolved = unresolvedBySequence.isEmpty()
                    ? null
                    : unresolvedBySequence.firstEntry().getValue();
            boolean commitEligible = result.ackable()
                    && (firstUnresolved == null || state.sequence() < firstUnresolved.sequence());
            RecordProcessResult blockerResult = firstUnresolved == null ? result : firstUnresolved.result();
            return new RecordCommitDecision(result, commitEligible, blockerResult);
        }

        private synchronized boolean markCommitted(TransportRecordPosition position) {
            PositionState removed = positions.remove(position);
            if (removed != null && removed.lifecycle() == PositionLifecycle.UNRESOLVED_FAIL) {
                unresolvedBySequence.remove(removed.sequence());
            }
            return positions.isEmpty();
        }
    }

    private enum PositionLifecycle {
        REGISTERED,
        ACKABLE_PENDING,
        UNRESOLVED_FAIL
    }

    private static final class PositionState {

        private final long sequence;
        private PositionLifecycle lifecycle = PositionLifecycle.REGISTERED;
        private RecordProcessResult result = RecordProcessResult.SUCCESS;

        private PositionState(long sequence) {
            this.sequence = sequence;
        }

        private long sequence() {
            return sequence;
        }

        private PositionLifecycle lifecycle() {
            return lifecycle;
        }

        private RecordProcessResult result() {
            return result;
        }

        private void apply(RecordProcessResult result) {
            this.result = result;
            this.lifecycle = result.ackable() ? PositionLifecycle.ACKABLE_PENDING : PositionLifecycle.UNRESOLVED_FAIL;
        }
    }

    private enum RecordProcessResult {
        SUCCESS(true, "0", "success"),
        CONFIRM_PENDING(true, "reliable-message.consume-confirm", "confirm_pending"),
        DUPLICATE(true, "reliable-message.duplicate", "duplicate"),
        IN_PROGRESS(false, "reliable-message.in_progress", "in_progress"),
        PREVIOUS_FAILURE_BLOCKED(false, "reliable-message.previous-failure-blocked", "previous_failure_blocked"),
        DECODE_FAIL(false, "reliable-message.decode", "decode_fail"),
        HANDLE_FAIL(false, "reliable-message.handle", "handle_fail"),
        CONSUME_FAIL(false, "reliable-message.consume", "consume_fail");

        private final boolean ackable;
        private final String code;
        private final String observationResult;

        RecordProcessResult(boolean ackable, String code, String observationResult) {
            this.ackable = ackable;
            this.code = code;
            this.observationResult = observationResult;
        }

        private boolean ackable() {
            return ackable;
        }

        private String code() {
            return code;
        }

        private String observationResult() {
            return observationResult;
        }
    }
}
