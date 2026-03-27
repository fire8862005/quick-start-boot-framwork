package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.TreeMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.exception.ReliableMessageDecodeException;
import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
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
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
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
    private final Map<String, MessageTransportConsumerHandle> handlesByListenerId = new ConcurrentHashMap<>();
    private final Map<String, ListenerRuntimeState> runtimeStatesByListenerId = new ConcurrentHashMap<>();
    private final Map<String, RegisteredListener> listenersById = new ConcurrentHashMap<>();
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
            throw new ReliableMessageConfigurationException(
                    "未检测到任何 reliable-message 监听器，当前实例无法启动消费链路。"
                            + "请至少声明一个 @ReliableMessageListener 或 ListenerDefinition；"
                            + "若当前实例无需消费，请移除 consumer starter 或关闭 quick.reliable-message.enabled");
        }
        assertConsumerInfrastructureAvailable(registry);
        List<RegisteredListener> listeners = registry.listeners();
        List<MessageTransportConsumerHandle> handles = consumerBinder.bind(registry, this::handleBatch,
                new ReliableConsumerRebalanceListener(consumerStateStore, recordFactory));
        if (handles.size() != listeners.size()) {
            throw new ReliableMessageConfigurationException("消费传输绑定器返回的 handle 数量与监听器数量不一致");
        }
        containers.addAll(handles);
        listenersById.clear();
        handlesByListenerId.clear();
        runtimeStatesByListenerId.clear();
        for (int index = 0; index < listeners.size(); index++) {
            RegisteredListener listener = listeners.get(index);
            listenersById.put(listener.definition().getId(), listener);
            handlesByListenerId.put(listener.definition().getId(), handles.get(index));
            runtimeStatesByListenerId.put(listener.definition().getId(), new ListenerRuntimeState(listener.definition().getId()));
        }
        containers.forEach(MessageTransportConsumerHandle::start);
        running = !containers.isEmpty();
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        containers.forEach(MessageTransportConsumerHandle::stop);
        runtimeStatesByListenerId.values().forEach(ListenerRuntimeState::markStopped);
        waitForInFlightTasks();
        containers.clear();
        handlesByListenerId.clear();
        running = false;
    }

    public boolean isRunning() {
        return running && !containers.isEmpty() && containers.stream().allMatch(MessageTransportConsumerHandle::isRunning);
    }

    public int getInFlightTaskCount() {
        return inFlightTasks.size();
    }

    public synchronized boolean pauseListener(String listenerId) {
        MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
        if (handle == null) {
            return false;
        }
        handle.pause();
        runtimeState(listenerId).markPaused(true);
        return true;
    }

    public synchronized boolean resumeListener(String listenerId) {
        MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
        if (handle == null) {
            return false;
        }
        handle.resume();
        runtimeState(listenerId).markPaused(false);
        return true;
    }

    public List<ListenerRuntimeSnapshot> listenerSnapshots() {
        List<ListenerRuntimeSnapshot> snapshots = new ArrayList<>();
        listenersById.values().forEach(listener -> {
            String listenerId = listener.definition().getId();
            MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
            ListenerRuntimeState state = runtimeStatesByListenerId.get(listenerId);
            if (state == null) {
                return;
            }
            snapshots.add(state.snapshot(
                    handle != null && handle.isRunning(),
                    handle != null && handle.isPaused()
            ));
        });
        return snapshots;
    }

    public int getBlockedListenerCount() {
        return (int) runtimeStatesByListenerId.values().stream()
                .filter(ListenerRuntimeState::isCurrentlyBlocked)
                .count();
    }

    public int getBlockedPartitionCount() {
        return runtimeStatesByListenerId.values().stream()
                .mapToInt(ListenerRuntimeState::blockedPartitionCount)
                .sum();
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
        ListenerRuntimeState runtimeState = runtimeState(registeredListener.definition().getId());
        runtimeState.incrementInflight();
        CompletableFuture<RecordProcessResult> future;
        try {
            future = CompletableFuture.supplyAsync(
                    () -> processRecord(registeredListener, record),
                    businessExecutor
            );
        } catch (RejectedExecutionException rejectedExecutionException) {
            runtimeState.decrementInflight();
            handleDispatchRejected(registeredListener, record, rejectedExecutionException);
            completions.offer(new RecordCompletion(index, commitToken, RecordProcessResult.CONSUME_FAIL));
            return;
        }
        inFlightTasks.add(future);
        future.whenComplete((processResult, throwable) -> {
            inFlightTasks.remove(future);
            runtimeState.decrementInflight();
            completions.offer(new RecordCompletion(
                    index,
                    commitToken,
                    throwable == null && processResult != null ? processResult : RecordProcessResult.CONSUME_FAIL
            ));
        });
    }

    private void handleDispatchRejected(RegisteredListener registeredListener,
                                        TransportMessageRecord record,
                                        RejectedExecutionException rejectedExecutionException) {
        String code = "reliable-message.consume";
        String result = "business-executor-rejected";
        try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge.openScope(record.attributes())) {
            ReliableMessageTraceEventLogger.error("rm.consume.dispatch_rejected",
                    buildReceiveFields(registeredListener, record, code, result),
                    "可靠消息业务线程池已满，本次投递转为消费失败",
                    rejectedExecutionException);
            saveConsumerWorkRecord(registeredListener, record, null, Instant.now(), code, result);
        }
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
        String observationResult = RecordProcessResult.SUCCESS.observationResult();
        org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage = null;
        ConsumerMessageRecord candidateConsumerMessageRecord = null;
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
                    candidateConsumerMessageRecord = recordFactory.buildConsumerMessageRecord(
                            decodedMessage, record.topic(), record.partition(), registeredListener.definition().getGroup(), record.offset());
                    ConsumerMessageClaimResult claimResult = consumerStateStore.tryClaimConsumerMessageRecord(
                            candidateConsumerMessageRecord,
                            resolveClaimTimeout(registeredListener)
                    );
                    if (claimResult == ConsumerMessageClaimResult.ALREADY_CONSUMED) {
                        code = "reliable-message.duplicate";
                        result = "消息已消费，忽略重复投递";
                        observationResult = RecordProcessResult.DUPLICATE.observationResult();
                        processResult = RecordProcessResult.DUPLICATE;
                        ReliableMessageTraceEventLogger.warn("rm.consume.duplicate",
                                buildMessageFields(registeredListener, record, decodedMessage, code, result),
                                "可靠消息命中重复消费");
                        return processResult;
                    }
                    if (claimResult == ConsumerMessageClaimResult.ALREADY_PARKED) {
                        code = "reliable-message.parked";
                        result = "消息已进入停车场，忽略重复投递";
                        observationResult = RecordProcessResult.PARKED_DUPLICATE.observationResult();
                        processResult = RecordProcessResult.PARKED_DUPLICATE;
                        ReliableMessageTraceEventLogger.warn("rm.consume.parked_duplicate",
                                buildMessageFields(registeredListener, record, decodedMessage, code, result),
                                "可靠消息已命中停车场，本次投递直接放行提交");
                        return processResult;
                    }
                    if (claimResult == ConsumerMessageClaimResult.IN_PROGRESS) {
                        code = "reliable-message.in_progress";
                        result = "消息仍在处理中，本次投递暂不放行提交";
                        observationResult = RecordProcessResult.IN_PROGRESS.observationResult();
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
                        if (!shouldParkFailure(registeredListener, RecordProcessResult.HANDLE_FAIL)) {
                            markConsumerMessageFailed(candidateConsumerMessageRecord);
                        }
                        throw exception;
                    }
                    try {
                        consumerStateStore.markConsumerMessageConsumed(candidateConsumerMessageRecord.id());
                        observationResult = RecordProcessResult.SUCCESS.observationResult();
                        processResult = RecordProcessResult.SUCCESS;
                    } catch (Exception exception) {
                        code = "reliable-message.consume-confirm";
                        result = "消费处理成功，但消费确认落库失败";
                        observationResult = RecordProcessResult.CONFIRM_PENDING.observationResult();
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
                observationResult = RecordProcessResult.DECODE_FAIL.observationResult();
                processResult = RecordProcessResult.DECODE_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.decode_fail",
                        buildReceiveFields(registeredListener, record, code, result),
                        "可靠消息解码失败",
                        decodeException);
                if (tryParkFailedRecord(registeredListener, record, null, null, code, result, processResult)) {
                    observationResult = RecordProcessResult.PARKED.observationResult();
                    processResult = RecordProcessResult.PARKED;
                }
            } catch (ReliableMessageHandleException handleException) {
                code = handleException.getCode();
                result = handleException.getMessage();
                observationResult = RecordProcessResult.HANDLE_FAIL.observationResult();
                processResult = RecordProcessResult.HANDLE_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        buildMessageFields(registeredListener, record, decodedMessage, code, result),
                        "可靠消息业务处理失败",
                        handleException);
                if (tryParkFailedRecord(registeredListener, record, decodedMessage, candidateConsumerMessageRecord, code, result, processResult)) {
                    observationResult = RecordProcessResult.PARKED.observationResult();
                    processResult = RecordProcessResult.PARKED;
                }
            } catch (Exception exception) {
                code = "reliable-message.consume";
                result = exception.getMessage();
                observationResult = RecordProcessResult.CONSUME_FAIL.observationResult();
                processResult = RecordProcessResult.CONSUME_FAIL;
                ReliableMessageTraceEventLogger.error("rm.consume.handle_fail",
                        buildMessageFields(registeredListener, record, decodedMessage, code, result),
                        "可靠消息消费链路失败",
                        exception);
            } finally {
                try (ReliableMessageObservationHandle.ObservationScope ignored = observationHandle.openScope()) {
                    observationHandle.stop(observationResult, code, "0".equals(code) ? null : new IllegalStateException(result));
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

    private boolean tryParkFailedRecord(RegisteredListener registeredListener,
                                        TransportMessageRecord record,
                                        org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
                                        ConsumerMessageRecord claimedRecord,
                                        String code,
                                        String result,
                                        RecordProcessResult failureResult) {
        if (!shouldParkFailure(registeredListener, failureResult)) {
            return false;
        }
        ConsumerParkedRecord parkedRecord = null;
        boolean parkedRecordSaved = false;
        try {
            ConsumerMessageRecord parkedClaimRecord = buildParkedClaimRecord(
                    registeredListener,
                    record,
                    decodedMessage,
                    claimedRecord
            );
            parkedRecord = buildParkedRecord(registeredListener, record, decodedMessage, parkedClaimRecord, code, result);
            consumerStateStore.saveConsumerParkedRecord(parkedRecord);
            parkedRecordSaved = true;
            consumerStateStore.parkConsumerMessageRecord(parkedClaimRecord);
            ReliableMessageTraceEventLogger.warn("rm.consume.parked",
                    buildParkedFields(registeredListener, parkedRecord),
                    "可靠消息已写入停车场，并放行后续连续区间 ack");
            observationCollector.recordParked(
                    ReliableMessageProviderDetector.detect(parkedRecord.topic(), registeredListener.definition().getSubscriptionType()),
                    parkedRecord.topic(),
                    parkedRecord.type(),
                    parkedRecord.subtype()
            );
            return true;
        } catch (Exception exception) {
            if (parkedRecordSaved && parkedRecord != null) {
                rollbackParkedRecord(registeredListener, parkedRecord);
            }
            ReliableMessageTraceEventLogger.error("rm.consume.park_fail",
                    buildParkFailureFields(registeredListener, record, decodedMessage, code, result),
                    "可靠消息停车落库失败，当前记录继续保持阻断",
                    exception);
            return false;
        }
    }

    /**
     * 停车流程先写 parked record，再切 claim 到 PARKED。
     * 如果第二步失败，这里必须尽力回滚第一步，避免留下“看起来可回放、实际上 claim 还没 parked”的脏记录。
     */
    private void rollbackParkedRecord(RegisteredListener registeredListener,
                                      ConsumerParkedRecord parkedRecord) {
        try {
            consumerStateStore.deleteConsumerParkedRecord(parkedRecord.id());
        } catch (Exception rollbackException) {
            ReliableMessageTraceEventLogger.error("rm.consume.park_rollback_fail",
                    buildParkedFields(registeredListener, parkedRecord),
                    "停车 claim 切换失败后，已写入的 parked record 回滚删除失败",
                    rollbackException);
        }
    }

    private boolean shouldParkFailure(RegisteredListener registeredListener, RecordProcessResult failureResult) {
        ConsumerFailurePolicy failurePolicy = resolveFailurePolicy(registeredListener);
        if (failurePolicy != ConsumerFailurePolicy.PARK_AND_ADVANCE) {
            return false;
        }
        return failureResult == RecordProcessResult.DECODE_FAIL || failureResult == RecordProcessResult.HANDLE_FAIL;
    }

    private ConsumerFailurePolicy resolveFailurePolicy(RegisteredListener registeredListener) {
        ConsumerFailurePolicy configured = registeredListener.definition().getFailurePolicy();
        return configured == null ? ConsumerFailurePolicy.BLOCK : configured;
    }

    private ConsumerMessageRecord buildParkedClaimRecord(RegisteredListener registeredListener,
                                                         TransportMessageRecord record,
                                                         org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
                                                         ConsumerMessageRecord claimedRecord) {
        if (claimedRecord != null) {
            return claimedRecord.withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
        }
        if (decodedMessage != null) {
            return recordFactory.buildConsumerMessageRecord(
                    decodedMessage,
                    record.topic(),
                    record.partition(),
                    registeredListener.definition().getGroup(),
                    record.offset()
            ).withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
        }
        org.dw.reliablemessage.api.model.ReliableMessage<?> rawMessage = tryDeserializeRawMessage(record.payload());
        if (rawMessage != null) {
            return recordFactory.buildConsumerMessageRecord(
                    rawMessage,
                    record.topic(),
                    record.partition(),
                    registeredListener.definition().getGroup(),
                    record.offset()
            ).withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
        }
        return recordFactory.buildRawConsumerMessageRecord(
                readFrameworkAttribute(record, "x-reliable-message-digest"),
                readFrameworkAttribute(record, "x-reliable-message-message-id"),
                record.topic(),
                record.partition(),
                registeredListener.definition().getGroup(),
                record.offset(),
                readFrameworkAttribute(record, "x-reliable-message-message-key")
        ).withState(org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED);
    }

    private ConsumerParkedRecord buildParkedRecord(RegisteredListener registeredListener,
                                                   TransportMessageRecord record,
                                                   org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
                                                   ConsumerMessageRecord parkedClaimRecord,
                                                   String code,
                                                   String result) {
        String traceParent = readTraceAttribute(record, ReliableMessageTraceLogKeys.TRACE_PARENT);
        String traceState = readTraceAttribute(record, ReliableMessageTraceLogKeys.TRACE_STATE);
        if (decodedMessage != null) {
            return recordFactory.buildConsumerParkedRecord(
                    decodedMessage,
                    parkedClaimRecord.id(),
                    record.topic(),
                    record.partition(),
                    registeredListener.definition().getGroup(),
                    record.offset(),
                    registeredListener.definition().getId(),
                    code,
                    result,
                    traceParent,
                    traceState
            );
        }
        org.dw.reliablemessage.api.model.ReliableMessage<?> rawMessage = tryDeserializeRawMessage(record.payload());
        if (rawMessage != null) {
            return recordFactory.buildConsumerParkedRecord(
                    rawMessage,
                    parkedClaimRecord.id(),
                    record.topic(),
                    record.partition(),
                    registeredListener.definition().getGroup(),
                    record.offset(),
                    registeredListener.definition().getId(),
                    code,
                    result,
                    traceParent,
                    traceState
            );
        }
        return recordFactory.buildRawConsumerParkedRecord(
                record.topic(),
                parkedClaimRecord.id(),
                record.partition(),
                registeredListener.definition().getGroup(),
                record.offset(),
                registeredListener.definition().getId(),
                readFrameworkAttribute(record, "x-reliable-message-digest"),
                "",
                readFrameworkAttribute(record, "x-reliable-message-message-key"),
                readFrameworkAttribute(record, "x-reliable-message-type"),
                readFrameworkAttribute(record, "x-reliable-message-subtype"),
                code,
                result,
                record.payload(),
                traceParent,
                traceState
        );
    }

    private org.dw.reliablemessage.api.model.ReliableMessage<?> tryDeserializeRawMessage(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        try {
            return digestGenerator.deserialize(payload);
        } catch (Exception exception) {
            return null;
        }
    }

    private String readTraceAttribute(TransportMessageRecord record, String key) {
        Map<String, String> attributes = record.attributes() == null ? Map.of() : record.attributes();
        String value = attributes.get(key);
        return value == null ? "" : value;
    }

    private String readFrameworkAttribute(TransportMessageRecord record, String key) {
        Map<String, String> attributes = record.attributes() == null ? Map.of() : record.attributes();
        String value = attributes.get(key);
        return value == null ? "" : value;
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

    private ListenerRuntimeState runtimeState(String listenerId) {
        return runtimeStatesByListenerId.computeIfAbsent(listenerId, ListenerRuntimeState::new);
    }

    private void refreshBlockedPartitions(RegisteredListener registeredListener) {
        Set<Integer> blockedPartitions = partitionCommitGate.snapshotBlockedPartitions(
                registeredListener.definition().getGroup(),
                registeredListener.definition().getTopic()
        );
        runtimeState(registeredListener.definition().getId()).retainBlockedPartitions(blockedPartitions);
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
            refreshBlockedPartitions(registeredListener);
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
            runtimeState(registeredListener.definition().getId()).markBlocked(new ListenerBlockedSnapshot(
                    blockedResult.code(),
                    blockedRecord.topic(),
                    blockedRecord.partition(),
                    blockedRecord.offset(),
                    extractDigest(blockedRecord),
                    Instant.now()
            ));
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

    private Map<String, String> buildParkedFields(RegisteredListener registeredListener,
                                                  ConsumerParkedRecord parkedRecord) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER,
                ReliableMessageProviderDetector.detect(parkedRecord.topic(), registeredListener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, parkedRecord.topic());
        fields.put(ReliableMessageTraceLogKeys.SUBSCRIPTION, registeredListener.definition().getSubscription());
        fields.put(ReliableMessageTraceLogKeys.LISTENER_ID, parkedRecord.listenerId());
        fields.put(ReliableMessageTraceLogKeys.GROUP, parkedRecord.groupId());
        if (parkedRecord.partition() != null) {
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(parkedRecord.partition()));
        }
        if (parkedRecord.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(parkedRecord.offset()));
        }
        if (parkedRecord.digest() != null && !parkedRecord.digest().isBlank()) {
            fields.put(ReliableMessageTraceLogKeys.DIGEST, parkedRecord.digest());
        }
        if (parkedRecord.messageKey() != null && !parkedRecord.messageKey().isBlank()) {
            fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, parkedRecord.messageKey());
        }
        if (parkedRecord.type() != null && !parkedRecord.type().isBlank()) {
            fields.put(ReliableMessageTraceLogKeys.TYPE, parkedRecord.type());
        }
        if (parkedRecord.subtype() != null && !parkedRecord.subtype().isBlank()) {
            fields.put(ReliableMessageTraceLogKeys.SUBTYPE, parkedRecord.subtype());
        }
        fields.put(ReliableMessageTraceLogKeys.CODE, parkedRecord.code());
        fields.put(ReliableMessageTraceLogKeys.RESULT, "parked");
        return fields;
    }

    private Map<String, String> buildParkFailureFields(RegisteredListener registeredListener,
                                                       TransportMessageRecord record,
                                                       org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
                                                       String code,
                                                       String result) {
        if (decodedMessage != null) {
            return buildMessageFields(registeredListener, record, decodedMessage, code, result);
        }
        return buildReceiveFields(registeredListener, record, code, result);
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

        private Set<Integer> snapshotBlockedPartitions(String groupId, String topic) {
            Set<Integer> blockedPartitions = new HashSet<>();
            states.forEach((partitionKey, state) -> {
                if (!partitionKey.groupId().equals(groupId) || !partitionKey.topic().equals(topic)) {
                    return;
                }
                if (state.hasUnresolvedFailure()) {
                    blockedPartitions.add(partitionKey.partition());
                }
            });
            return blockedPartitions;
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

        private synchronized boolean hasUnresolvedFailure() {
            return !unresolvedBySequence.isEmpty();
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
        PARKED(true, "reliable-message.parked", "parked"),
        PARKED_DUPLICATE(true, "reliable-message.parked", "parked_duplicate"),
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

    private String extractDigest(TransportMessageRecord record) {
        Map<String, String> attributes = record.attributes() == null ? Map.of() : record.attributes();
        String digest = attributes.get("x-reliable-message-digest");
        return digest == null ? "" : digest;
    }

    public record ListenerBlockedSnapshot(
            String code,
            String topic,
            Integer partition,
            Long offset,
            String digest,
            Instant happenedAt
    ) {
    }

    public record ListenerRuntimeSnapshot(
            String listenerId,
            boolean running,
            boolean paused,
            int inflight,
            boolean blocked,
            int blockedPartitionCount,
            ListenerBlockedSnapshot lastBlocked
    ) {
    }

    private static final class ListenerRuntimeState {

        private final String listenerId;
        private final java.util.concurrent.atomic.AtomicInteger inflight = new java.util.concurrent.atomic.AtomicInteger();
        private final Map<Integer, ListenerBlockedSnapshot> blockedByPartition = new ConcurrentHashMap<>();
        private volatile ListenerBlockedSnapshot lastBlocked;
        private volatile boolean paused;

        private ListenerRuntimeState(String listenerId) {
            this.listenerId = listenerId;
        }

        private void incrementInflight() {
            inflight.incrementAndGet();
        }

        private void decrementInflight() {
            inflight.updateAndGet(current -> Math.max(0, current - 1));
        }

        private void markBlocked(ListenerBlockedSnapshot snapshot) {
            blockedByPartition.put(snapshot.partition(), snapshot);
            lastBlocked = snapshot;
        }

        private void retainBlockedPartitions(Set<Integer> partitions) {
            blockedByPartition.keySet().removeIf(partition -> !partitions.contains(partition));
        }

        private void markPaused(boolean paused) {
            this.paused = paused;
        }

        private void markStopped() {
            this.paused = false;
        }

        private boolean isCurrentlyBlocked() {
            return !blockedByPartition.isEmpty();
        }

        private int blockedPartitionCount() {
            return blockedByPartition.size();
        }

        private ListenerRuntimeSnapshot snapshot(boolean running, boolean pausedFromHandle) {
            return new ListenerRuntimeSnapshot(
                    listenerId,
                    running,
                    pausedFromHandle || paused,
                    inflight.get(),
                    isCurrentlyBlocked(),
                    blockedPartitionCount(),
                    lastBlocked
            );
        }
    }
}
