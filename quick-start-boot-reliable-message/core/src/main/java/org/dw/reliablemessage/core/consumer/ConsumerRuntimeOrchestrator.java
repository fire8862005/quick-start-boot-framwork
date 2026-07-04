package org.dw.reliablemessage.core.consumer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.exception.ReliableMessageDecodeException;
import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;
import org.dw.reliablemessage.api.port.ConsumerMessageClaimResult;
import org.dw.reliablemessage.api.listener.ListenerMode;
import org.dw.reliablemessage.api.observability.ReliableMessageConsumeObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.api.port.ConsumerStateStore;
import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerBlockState;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitState;
import org.dw.reliablemessage.api.store.model.ConsumerMessageRecord;
import org.dw.reliablemessage.api.store.model.ConsumerOffsetRecord;
import org.dw.reliablemessage.api.store.model.ConsumerParkedRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;
import org.dw.reliablemessage.api.store.model.ConsumerRetryRecord;
import org.dw.reliablemessage.api.store.model.ConsumerRetryState;
import org.dw.reliablemessage.api.store.model.ConsumerWorkRecord;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageAsyncOperations;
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
import quick.start.boot.core.attribute.AttributeKey;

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
    private final ConsumerFailureDecisionEngine failureDecisionEngine = new ConsumerFailureDecisionEngine();
    private final PartitionCommitGate partitionCommitGate = new PartitionCommitGate();
    private final PartitionExecutionGate partitionExecutionGate = new PartitionExecutionGate();
    private final List<MessageTransportConsumerHandle> containers = new ArrayList<>();
    private final Set<CompletableFuture<?>> inFlightTasks = ConcurrentHashMap.newKeySet();
    private final Map<String, MessageTransportConsumerHandle> handlesByListenerId = new ConcurrentHashMap<>();
    private final Map<String, ListenerRuntimeState> runtimeStatesByListenerId = new ConcurrentHashMap<>();
    private final Map<String, RegisteredListener> listenersById = new ConcurrentHashMap<>();
    private final ScheduledExecutorService retryScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "reliable-message-consumer-retry");
        thread.setDaemon(true);
        return thread;
    });
    private ScheduledFuture<?> retryFuture;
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
        retryFuture = retryScheduler.scheduleWithFixedDelay(this::processDueConsumerRetries,
                1L,
                Math.max(1L, pollTimeoutMillis),
                TimeUnit.MILLISECONDS);
        running = !containers.isEmpty();
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        if (retryFuture != null) {
            retryFuture.cancel(true);
            retryFuture = null;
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

    public synchronized ConsumerControlResult pauseListener(String listenerId) {
        MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
        if (handle == null) {
            return ConsumerControlResult.notFound("listener-not-found");
        }
        if (!handle.supportsPauseResume()) {
            return ConsumerControlResult.unsupported("listener-pause-resume-unsupported");
        }
        handle.pause();
        runtimeState(listenerId).markPaused(true);
        return ConsumerControlResult.ok("listener-paused");
    }

    public synchronized ConsumerControlResult resumeListener(String listenerId) {
        MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
        if (handle == null) {
            return ConsumerControlResult.notFound("listener-not-found");
        }
        if (!handle.supportsPauseResume()) {
            return ConsumerControlResult.unsupported("listener-pause-resume-unsupported");
        }
        handle.resume();
        runtimeState(listenerId).markPaused(false);
        return ConsumerControlResult.ok("listener-resumed");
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
        // 同一 group/topic/partition 内只派发当前前缀记录，避免前序 BLOCK/RETRY_HANDOFF 后，
        // 后续记录已经进入业务 listener 产生副作用；不同分区仍可并发推进。
        BatchPartitionDispatcher partitionDispatcher =
                new BatchPartitionDispatcher(registeredListener, records, completions);
        partitionDispatcher.dispatchInitialRecords();
        awaitBatchCompletion(records.size(), completions, dispatchCoordinator, partitionDispatcher);
    }

    private boolean isDurableBlockActive(RegisteredListener registeredListener, TransportMessageRecord record) {
        try {
            java.util.Optional<ConsumerBlockRecord> blockRecord = consumerStateStore.findBlockingConsumerBlockRecord(
                            registeredListener.definition().getId(),
                            registeredListener.definition().getGroup(),
                            record.topic(),
                            record.partition());
            return blockRecord != null && blockRecord.isPresent();
        } catch (Exception exception) {
            ReliableMessageTraceEventLogger.error("rm.consume.block_lookup_fail",
                    buildReceiveFields(registeredListener, record, "reliable-message.block.lookup", "block lookup failed"),
                    "查询消费持久化阻断记录失败，当前投递保持阻断",
                    exception);
            return true;
        }
    }

    private void dispatchRecord(RegisteredListener registeredListener,
                                TransportMessageRecord record,
                                RecordCommitToken commitToken,
                                PartitionExecutionLease executionLease,
                                int index,
                                LinkedBlockingQueue<RecordCompletion> completions) {
        ListenerRuntimeState runtimeState = runtimeState(registeredListener.definition().getId());
        runtimeState.incrementInflight();
        CompletableFuture<RecordProcessResult> future;
        try {
            future = ReliableMessageAsyncOperations.supply(businessExecutor,
                    () -> processRecord(registeredListener, record));
        } catch (RejectedExecutionException rejectedExecutionException) {
            runtimeState.decrementInflight();
            executionLease.close();
            handleDispatchRejected(registeredListener, record, rejectedExecutionException);
            completions.offer(new RecordCompletion(index, commitToken, RecordProcessResult.CONSUME_FAIL));
            return;
        }
        inFlightTasks.add(future);
        future.whenComplete((processResult, throwable) -> {
            inFlightTasks.remove(future);
            runtimeState.decrementInflight();
            executionLease.close();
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
                                      BatchDispatchCoordinator dispatchCoordinator,
                                      BatchPartitionDispatcher partitionDispatcher) {
        int completedCount = 0;
        while (completedCount < expectedRecords) {
            try {
                RecordCompletion completion = completions.poll(pollTimeoutMillis, TimeUnit.MILLISECONDS);
                if (completion == null) {
                    continue;
                }
                dispatchCoordinator.markCompleted(completion);
                partitionDispatcher.markCompleted(completion);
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
                    String claimOwner = buildClaimOwner(registeredListener, record);
                    candidateConsumerMessageRecord = candidateConsumerMessageRecord.withClaimOwner(claimOwner);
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
                    try (ClaimLeaseGuard leaseGuard = ClaimLeaseGuard.start(
                            consumerStateStore,
                            candidateConsumerMessageRecord.id(),
                            claimOwner,
                            resolveClaimTimeout(registeredListener))) {
                        invokeBusinessHandler(registeredListener, decodedMessage);
                        leaseGuard.assertActive();
                        ReliableMessageTraceEventLogger.info("rm.consume.handle_success",
                                buildMessageFields(registeredListener, record, decodedMessage, "0", "success"),
                                "可靠消息消费处理成功");
                    } catch (Exception exception) {
                        ConsumerFailureDecision failureDecision = failureDecisionEngine.decide(
                                resolveFailurePolicy(registeredListener),
                                registeredListener.definition().getRetryOptions(),
                                1
                        );
                        RecordProcessResult failureProcessResult = handleBusinessFailureDecision(registeredListener,
                                record,
                                decodedMessage,
                                candidateConsumerMessageRecord,
                                claimOwner,
                                failureDecision,
                                RecordProcessResult.HANDLE_FAIL.code(),
                                describeFailure(exception));
                        if (failureProcessResult == RecordProcessResult.RETRY_HANDOFF) {
                            code = failureProcessResult.code();
                            result = "业务失败已转入应用侧 retry，当前投递完成 handoff";
                            observationResult = failureProcessResult.observationResult();
                            processResult = failureProcessResult;
                            return processResult;
                        }
                        throw exception;
                    }
                    try {
                        if (!consumerStateStore.markConsumerMessageConsumed(candidateConsumerMessageRecord.id(), claimOwner)) {
                            code = "reliable-message.claim-owner-lost";
                            result = "消费处理成功，但 claim 已被其他 owner 接管";
                            observationResult = RecordProcessResult.CLAIM_OWNER_LOST.observationResult();
                            processResult = RecordProcessResult.CLAIM_OWNER_LOST;
                            ReliableMessageTraceEventLogger.warn("rm.consume.claim_owner_lost",
                                    buildMessageFields(registeredListener, record, decodedMessage, code, result),
                                    "消费处理成功后确认失败，当前处理线程已失去 claim owner");
                            return processResult;
                        }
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
        String claimOwner = consumerMessageRecord.claimOwner();
        if (claimOwner == null || claimOwner.isBlank()) {
            consumerStateStore.markConsumerMessageFailed(consumerMessageRecord.id());
            return;
        }
        consumerStateStore.markConsumerMessageFailed(consumerMessageRecord.id(), claimOwner);
    }

    private void processDueConsumerRetries() {
        List<ConsumerRetryRecord> dueRecords;
        try {
            dueRecords = consumerStateStore.findDueConsumerRetryRecords(Instant.now(), batchCommitSize);
        } catch (Exception exception) {
            return;
        }
        for (ConsumerRetryRecord retryRecord : dueRecords) {
            processConsumerRetry(retryRecord);
        }
    }

    private void processConsumerRetry(ConsumerRetryRecord retryRecord) {
        RegisteredListener registeredListener = listenersById.get(retryRecord.listenerId());
        if (registeredListener == null) {
            Instant orphanedAt = Instant.now();
            consumerStateStore.markConsumerRetryOrphaned(retryRecord.id(), "listener-not-found", orphanedAt);
            ReliableMessageTraceEventLogger.warn("rm.consume.retry_orphaned",
                    Map.of(
                            ReliableMessageTraceLogKeys.LISTENER_ID, safeString(retryRecord.listenerId()),
                            ReliableMessageTraceLogKeys.TOPIC, safeString(retryRecord.topic()),
                            ReliableMessageTraceLogKeys.GROUP, safeString(retryRecord.groupId()),
                            ReliableMessageTraceLogKeys.CODE, "reliable-message.retry.orphaned",
                            ReliableMessageTraceLogKeys.RESULT, "listener-not-found"
                    ),
                    "应用侧重试任务找不到 listener，已隔离为 ORPHANED");
            return;
        }
        String retryOwner = buildConsumerRetryOwner(retryRecord);
        if (!consumerStateStore.tryAcquireConsumerRetry(retryRecord.id(), retryOwner, Instant.now(), resolveClaimTimeout(registeredListener))) {
            return;
        }
        RetryLeaseGuard retryLeaseGuard = RetryLeaseGuard.start(
                consumerStateStore,
                retryRecord.id(),
                retryOwner,
                resolveClaimTimeout(registeredListener)
        );
        try (retryLeaseGuard) {
            if (!consumerStateStore.isConsumerMessageRetryWaiting(retryRecord.claimId())) {
                retryLeaseGuard.assertActive();
                consumerStateStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, Instant.now());
                if (consumerStateStore.isConsumerMessageRetryExhausted(retryRecord.claimId())) {
                    consumerStateStore.markConsumerBlockRetryExhausted(
                            buildConsumerBlockRecordId(retryRecord.claimId()),
                            Instant.now());
                } else {
                    releaseConsumerBlock(registeredListener, retryRecord, "claim-already-resolved");
                }
                return;
            }
            org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage = digestGenerator.deserialize(
                    retryRecord.payload(),
                    registeredListener.definition().getPayloadType()
            );
            invokeBusinessHandler(registeredListener, decodedMessage);
            retryLeaseGuard.assertActive();
            Instant completedAt = Instant.now();
            if (consumerStateStore.markConsumerMessageConsumedAfterRetry(retryRecord.claimId(), completedAt)) {
                retryLeaseGuard.assertActive();
                consumerStateStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, completedAt);
                releaseConsumerBlock(registeredListener, retryRecord, "retry-consumed");
            } else {
                consumerStateStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
            }
        } catch (RetryLeaseLostException exception) {
            releaseConsumerRetry(registeredListener, retryRecord, retryOwner, "retry-lease-lost");
        } catch (Exception exception) {
            if (!retryLeaseGuard.isActive()) {
                releaseConsumerRetry(registeredListener, retryRecord, retryOwner, "retry-lease-lost");
                return;
            }
            try {
                handleConsumerRetryFailure(registeredListener, retryRecord, retryOwner, retryLeaseGuard, exception);
            } catch (RetryLeaseLostException leaseLostException) {
                releaseConsumerRetry(registeredListener, retryRecord, retryOwner, "retry-lease-lost");
            }
        }
    }

    private void handleConsumerRetryFailure(RegisteredListener registeredListener,
                                            ConsumerRetryRecord retryRecord,
                                            String retryOwner,
                                            RetryLeaseGuard retryLeaseGuard,
                                            Exception exception) {
        ConsumerFailureDecision failureDecision = failureDecisionEngine.decide(
                resolveFailurePolicy(registeredListener),
                registeredListener.definition().getRetryOptions(),
                retryRecord.attempt()
        );
        if (failureDecision.action() == ConsumerFailureDecision.Action.SCHEDULE_RETRY) {
            Instant now = Instant.now();
            retryLeaseGuard.assertActive();
            consumerStateStore.rescheduleConsumerRetryRecord(new ConsumerRetryRecord(
                    retryRecord.id(),
                    retryRecord.claimId(),
                    retryRecord.listenerId(),
                    retryRecord.topic(),
                    retryRecord.partition(),
                    retryRecord.groupId(),
                    retryRecord.offset(),
                    retryRecord.messageKey(),
                    retryRecord.digest(),
                    retryRecord.messageId(),
                    retryRecord.payload(),
                    retryRecord.headers(),
                    failureDecision.nextAttempt(),
                    retryRecord.maxAttempts(),
                    now.plus(failureDecision.nextBackoff()),
                    RecordProcessResult.HANDLE_FAIL.code(),
                    describeFailure(exception),
                    ConsumerRetryState.WAITING,
                    "",
                    null,
                    retryRecord.createdAt(),
                    now
            ), retryOwner);
            return;
        }
        if (failureDecision.action() == ConsumerFailureDecision.Action.PARK_AND_ADVANCE) {
            parkRetryExhaustedRecord(registeredListener, retryRecord, retryOwner, retryLeaseGuard, exception);
            return;
        }
        Instant failedAt = Instant.now();
        retryLeaseGuard.assertActive();
        if (consumerStateStore.markConsumerMessageFailedAfterRetry(retryRecord.claimId(), failedAt)) {
            retryLeaseGuard.assertActive();
            consumerStateStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, failedAt);
            retryLeaseGuard.assertActive();
            consumerStateStore.markConsumerBlockRetryExhausted(buildConsumerBlockRecordId(retryRecord.claimId()), failedAt);
        } else {
            consumerStateStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
        }
    }

    private void parkRetryExhaustedRecord(RegisteredListener registeredListener,
                                          ConsumerRetryRecord retryRecord,
                                          String retryOwner,
                                          RetryLeaseGuard retryLeaseGuard,
                                          Exception exception) {
        TransportMessageRecord record = toTransportMessageRecord(retryRecord);
        ConsumerMessageRecord parkedClaimRecord = new ConsumerMessageRecord(
                retryRecord.claimId(),
                retryRecord.digest(),
                retryRecord.messageId(),
                retryRecord.topic(),
                retryRecord.partition(),
                retryRecord.groupId(),
                retryRecord.offset(),
                retryRecord.messageKey(),
                retryRecord.createdAt(),
                org.dw.reliablemessage.api.store.model.ConsumerMessageState.PARKED.name(),
                Instant.now()
        );
        ConsumerParkedRecord parkedRecord = buildParkedRecord(registeredListener,
                record,
                null,
                parkedClaimRecord,
                RecordProcessResult.HANDLE_FAIL.code(),
                describeFailure(exception));
        retryLeaseGuard.assertActive();
        consumerStateStore.saveConsumerParkedRecord(parkedRecord);
        Instant parkedAt = Instant.now();
        try {
            retryLeaseGuard.assertActive();
            if (consumerStateStore.parkConsumerMessageRecordAfterRetry(retryRecord.claimId(), parkedClaimRecord, parkedAt)) {
                retryLeaseGuard.assertActive();
                consumerStateStore.markConsumerRetryCompleted(retryRecord.id(), retryOwner, parkedAt);
                retryLeaseGuard.assertActive();
                releaseConsumerBlock(registeredListener, retryRecord, "retry-parked");
            } else {
                rollbackParkedRecord(registeredListener, parkedRecord);
                consumerStateStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
            }
        } catch (RetryLeaseLostException exceptionWhileParking) {
            rollbackParkedRecord(registeredListener, parkedRecord);
            throw exceptionWhileParking;
        }
    }

    private void releaseConsumerRetry(RegisteredListener registeredListener,
                                      ConsumerRetryRecord retryRecord,
                                      String retryOwner,
                                      String reason) {
        try {
            consumerStateStore.releaseConsumerRetry(retryRecord.id(), retryOwner);
        } catch (Exception exception) {
            ReliableMessageTraceEventLogger.error("rm.consume.retry_release_fail",
                    buildRetryFields(registeredListener, retryRecord, "reliable-message.retry-release", reason),
                    "应用侧 retry owner 释放失败，需要等待租约过期后再次扫描",
                    exception);
        }
    }

    private void releaseConsumerBlock(RegisteredListener registeredListener,
                                      ConsumerRetryRecord retryRecord,
                                      String reason) {
        try {
            consumerStateStore.deleteConsumerBlockRecord(buildConsumerBlockRecordId(retryRecord.claimId()));
        } catch (Exception exception) {
            ReliableMessageTraceEventLogger.error("rm.consume.retry_block_release_fail",
                    buildRetryFields(registeredListener, retryRecord, "reliable-message.retry-block-release", reason),
                    "应用侧 retry 已进入终态，但持久化阻断记录删除失败，需要人工关注",
                    exception);
        }
    }

    private Map<String, String> buildRetryFields(RegisteredListener registeredListener,
                                                 ConsumerRetryRecord retryRecord,
                                                 String code,
                                                 String result) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(ReliableMessageTraceLogKeys.PROVIDER,
                ReliableMessageProviderDetector.detect(retryRecord.topic(), registeredListener.definition().getSubscriptionType()));
        fields.put(ReliableMessageTraceLogKeys.TOPIC, retryRecord.topic());
        fields.put(ReliableMessageTraceLogKeys.SUBSCRIPTION, registeredListener.definition().getSubscription());
        fields.put(ReliableMessageTraceLogKeys.LISTENER_ID, retryRecord.listenerId());
        fields.put(ReliableMessageTraceLogKeys.GROUP, retryRecord.groupId());
        if (retryRecord.partition() != null) {
            fields.put(ReliableMessageTraceLogKeys.PARTITION, String.valueOf(retryRecord.partition()));
        }
        if (retryRecord.offset() != null) {
            fields.put(ReliableMessageTraceLogKeys.OFFSET, String.valueOf(retryRecord.offset()));
        }
        fields.put(ReliableMessageTraceLogKeys.DIGEST, retryRecord.digest());
        fields.put(ReliableMessageTraceLogKeys.MESSAGE_KEY, retryRecord.messageKey());
        fields.put(ReliableMessageTraceLogKeys.CODE, code);
        fields.put(ReliableMessageTraceLogKeys.RESULT, result);
        return fields;
    }

    private TransportMessageRecord toTransportMessageRecord(ConsumerRetryRecord retryRecord) {
        return new TransportMessageRecord(
                retryRecord.topic(),
                retryRecord.partition() == null ? 0 : retryRecord.partition(),
                retryRecord.offset(),
                null,
                retryRecord.payload(),
                retryRecord.headers()
        );
    }

    private String buildConsumerRetryOwner(ConsumerRetryRecord retryRecord) {
        return retryRecord.listenerId()
                + "|retry|"
                + retryRecord.id()
                + "|"
                + java.util.UUID.randomUUID();
    }

    private RecordProcessResult handleBusinessFailureDecision(RegisteredListener registeredListener,
                                                              TransportMessageRecord record,
                                                              org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
                                                              ConsumerMessageRecord claimedRecord,
                                                              String claimOwner,
                                                              ConsumerFailureDecision failureDecision,
                                                              String code,
                                                              String result) {
        if (failureDecision.action() == ConsumerFailureDecision.Action.SCHEDULE_RETRY) {
            return scheduleConsumerRetry(registeredListener, record, decodedMessage, claimedRecord,
                    claimOwner, failureDecision, code, result);
        }
        if (failureDecision.action() == ConsumerFailureDecision.Action.PARK_AND_ADVANCE) {
            return RecordProcessResult.HANDLE_FAIL;
        }
        markConsumerMessageFailed(claimedRecord);
        return RecordProcessResult.HANDLE_FAIL;
    }

    private RecordProcessResult scheduleConsumerRetry(RegisteredListener registeredListener,
                                                      TransportMessageRecord record,
                                                      org.dw.reliablemessage.api.model.ReliableMessage<?> decodedMessage,
                                                      ConsumerMessageRecord claimedRecord,
                                                      String claimOwner,
                                                      ConsumerFailureDecision failureDecision,
                                                      String code,
                                                      String result) {
        if (claimedRecord == null) {
            return RecordProcessResult.HANDLE_FAIL;
        }
        Instant now = Instant.now();
        ConsumerRetryOptions retryOptions = registeredListener.definition().getRetryOptions();
        ConsumerRetryRecord retryRecord = new ConsumerRetryRecord(
                buildConsumerRetryRecordId(claimedRecord.id(), failureDecision.nextAttempt()),
                claimedRecord.id(),
                registeredListener.definition().getId(),
                record.topic(),
                record.partition(),
                registeredListener.definition().getGroup(),
                record.offset(),
                claimedRecord.messageKey(),
                claimedRecord.digest(),
                claimedRecord.messageId(),
                record.payload(),
                record.attributes(),
                failureDecision.nextAttempt(),
                retryOptions.maxAttempts(),
                now.plus(failureDecision.nextBackoff()),
                code,
                result,
                ConsumerRetryState.WAITING,
                "",
                null,
                now,
                now
        );
        ConsumerBlockRecord blockRecord = new ConsumerBlockRecord(
                buildConsumerBlockRecordId(claimedRecord.id()),
                claimedRecord.id(),
                retryRecord.id(),
                registeredListener.definition().getId(),
                record.topic(),
                record.partition(),
                registeredListener.definition().getGroup(),
                record.offset(),
                claimedRecord.messageKey(),
                claimedRecord.digest(),
                claimedRecord.messageId(),
                code,
                result,
                ConsumerBlockState.ACTIVE,
                now,
                now
        );
        // retry task、durable block 和 claim 等待态必须由 store 作为一个交接单元完成，
        // 避免进程在三步之间崩溃后留下“有 retry/block 但 claim 未等待”的不可恢复半状态。
        if (!consumerStateStore.handoffConsumerMessageToRetry(new ConsumerRetryHandoffCommand(
                claimedRecord.id(),
                claimOwner,
                retryRecord,
                blockRecord,
                now
        ))) {
            return RecordProcessResult.HANDLE_FAIL;
        }
        ReliableMessageTraceEventLogger.warn("rm.consume.retry_scheduled",
                buildMessageFields(registeredListener, record, decodedMessage, code, result),
                "可靠消息业务处理失败，已转入应用侧延迟重试");
        return RecordProcessResult.RETRY_HANDOFF;
    }

    private String describeFailure(Exception exception) {
        Throwable current = exception;
        Throwable deepest = exception;
        while (current != null) {
            deepest = current;
            current = current.getCause();
        }
        String message = deepest == null ? null : deepest.getMessage();
        if (message == null || message.isBlank()) {
            message = exception == null ? null : exception.getMessage();
        }
        return message == null || message.isBlank() ? "消费处理失败" : message;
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
            parkConsumerClaim(parkedClaimRecord);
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

    private void parkConsumerClaim(ConsumerMessageRecord parkedClaimRecord) {
        String claimOwner = parkedClaimRecord.claimOwner();
        if (claimOwner == null || claimOwner.isBlank()) {
            consumerStateStore.parkConsumerMessageRecord(parkedClaimRecord);
            return;
        }
        if (!consumerStateStore.parkConsumerMessageRecord(parkedClaimRecord.id(), claimOwner, parkedClaimRecord)) {
            throw new IllegalStateException("消费 claim 已被其他 owner 接管，不能进入停车场: " + parkedClaimRecord.id());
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

    private String buildConsumerRetryRecordId(String claimId, int attempt) {
        return claimId + "-retry-" + attempt;
    }

    private String buildConsumerBlockRecordId(String claimId) {
        return claimId + "-block";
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
                readFrameworkAttribute(record, ReliableMessageAttributeKeys.DIGEST),
                readFrameworkAttribute(record, ReliableMessageAttributeKeys.MESSAGE_ID),
                record.topic(),
                record.partition(),
                registeredListener.definition().getGroup(),
                record.offset(),
                readFrameworkAttribute(record, ReliableMessageAttributeKeys.MESSAGE_KEY)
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
                readFrameworkAttribute(record, ReliableMessageAttributeKeys.DIGEST),
                "",
                readFrameworkAttribute(record, ReliableMessageAttributeKeys.MESSAGE_KEY),
                readFrameworkAttribute(record, ReliableMessageAttributeKeys.TYPE),
                readFrameworkAttribute(record, ReliableMessageAttributeKeys.SUBTYPE),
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
        String value = record.attributes().get(key);
        return value == null ? "" : value;
    }

    private String readFrameworkAttribute(TransportMessageRecord record, AttributeKey<String> key) {
        String value = record.getAttribute(key);
        return value == null ? "" : value;
    }

    private String buildClaimOwner(RegisteredListener registeredListener, TransportMessageRecord record) {
        return registeredListener.definition().getId()
                + "|" + record.topic()
                + "|" + record.partition()
                + "|" + (record.offset() == null ? "na" : record.offset())
                + "|" + java.util.UUID.randomUUID();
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

    private void saveOffsetsAndMarkCommits(String group,
                                           Map<TransportTopicPartition, TransportConsumerPosition> offsets,
                                           Map<TransportTopicPartition, ConsumerCommitRecord> commitRecords) {
        offsets.forEach((topicPartition, position) -> {
            consumerStateStore.saveOffset(recordFactory.buildConsumerOffsetRecord(
                    topicPartition.topic(),
                    topicPartition.partition(),
                    group,
                    position == null ? null : position.offset(),
                    position == null ? null : position.cursor()
            ));
            ConsumerCommitRecord commitRecord = commitRecords.get(topicPartition);
            if (commitRecord != null) {
                consumerStateStore.markConsumerCommitOffsetSaved(commitRecord.id(), Instant.now());
            }
        });
    }

    private ConsumerCommitRecord buildConsumerCommitRecord(String group,
                                                           TransportTopicPartition topicPartition,
                                                           TransportConsumerPosition position) {
        Instant now = Instant.now();
        Long offset = position == null ? null : position.offset();
        String cursor = position == null ? null : position.cursor();
        String attemptId = UUID.randomUUID().toString();
        return new ConsumerCommitRecord(
                topicPartition.topic() + "-" + topicPartition.partition() + "-" + group + "-"
                        + commitPositionIdPart(offset, cursor) + "-attempt-" + attemptId,
                topicPartition.topic(),
                topicPartition.partition(),
                group,
                offset,
                cursor,
                ConsumerCommitState.PENDING,
                now,
                now,
                null,
                null
        );
    }

    private String commitPositionIdPart(Long offset, String cursor) {
        if (offset != null) {
            return String.valueOf(offset);
        }
        if (cursor == null || cursor.isBlank()) {
            return "cursor-empty";
        }
        return "cursor-" + sha256Hex(cursor);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256 摘要算法", ex);
        }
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
                Optional<ConsumerOffsetRecord> storedOffset = consumerStateStore.findOffset(partition.topic(), partition.partition(), groupId);
                Optional<ConsumerCommitRecord> latestAckedCommit = consumerStateStore.findLatestAckedConsumerCommit(
                        partition.topic(), partition.partition(), groupId);
                resolveRecoveryPosition(storedOffset, latestAckedCommit)
                        .ifPresent(position -> consumer.seek(partition, position));
            }
        }

        private Optional<TransportConsumerPosition> resolveRecoveryPosition(Optional<ConsumerOffsetRecord> storedOffset,
                                                                            Optional<ConsumerCommitRecord> latestAckedCommit) {
            TransportConsumerPosition offsetPosition = storedOffset
                    .map(offsetRecord -> new TransportConsumerPosition(offsetRecord.offset(), offsetRecord.cursor()))
                    .orElse(null);
            TransportConsumerPosition ledgerPosition = latestAckedCommit
                    .map(commitRecord -> new TransportConsumerPosition(commitRecord.offset(), commitRecord.cursor()))
                    .orElse(null);
            if (offsetPosition == null) {
                return Optional.ofNullable(ledgerPosition);
            }
            if (ledgerPosition == null) {
                return Optional.of(offsetPosition);
            }
            if (ledgerPosition.offset() != null && (offsetPosition.offset() == null || ledgerPosition.offset() > offsetPosition.offset())) {
                return Optional.of(ledgerPosition);
            }
            return Optional.of(offsetPosition);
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
        private boolean stoppedByBarrier;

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
            if (stoppedByBarrier) {
                return;
            }
            while (nextReadyIndex < records.size()) {
                RecordCommitDecision decision = decisions[nextReadyIndex];
                if (decision == null || !decision.commitEligible()) {
                    break;
                }
                nextReadyIndex++;
                if (decision.result().barrierAfterCommit()) {
                    break;
                }
            }
            int readyCount = nextReadyIndex - lastCommittedIndex - 1;
            while (readyCount >= batchCommitSize) {
                int commitIndex = lastCommittedIndex + batchCommitSize;
                commitRange(lastCommittedIndex + 1, commitIndex);
                lastCommittedIndex = commitIndex;
                if (stoppedByBarrier) {
                    return;
                }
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
            Map<TransportTopicPartition, ConsumerCommitRecord> commitRecords = new LinkedHashMap<>();
            List<TransportMessageRecord> committedRecords = new ArrayList<>();
            boolean barrierIncluded = false;
            for (int index = fromIndex; index <= toIndex; index++) {
                TransportMessageRecord record = records.get(index);
                RecordCommitDecision decision = decisions[index];
                barrierIncluded = barrierIncluded || decision != null && decision.result().barrierAfterCommit();
                TransportTopicPartition topicPartition = new TransportTopicPartition(record.topic(), record.partition());
                TransportConsumerPosition position = new TransportConsumerPosition(record.offset() == null ? null : record.offset() + 1, record.cursor());
                offsets.put(topicPartition, position);
                committedRecords.add(record);
            }
            offsets.forEach((topicPartition, position) -> {
                ConsumerCommitRecord commitRecord = buildConsumerCommitRecord(groupId, topicPartition, position);
                consumerStateStore.saveConsumerCommitRecord(commitRecord);
                commitRecords.put(topicPartition, commitRecord);
            });
            if (toIndex >= records.size() - 1) {
                acknowledgment.acknowledgeAll();
            } else if (acknowledgment.supportsPrefixAcknowledge()) {
                acknowledgment.acknowledgePrefix(toIndex);
            } else {
                throw new IllegalStateException("当前 provider 不支持批内前缀 ack，但框架需要提交批次前缀");
            }
            commitRecords.values().forEach(commitRecord -> consumerStateStore.markConsumerCommitAcked(commitRecord.id(), Instant.now()));
            saveOffsetsAndMarkCommits(groupId, offsets, commitRecords);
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
            if (barrierIncluded) {
                stoppedByBarrier = true;
                if (toIndex + 1 < records.size()) {
                    logBlockedRecord(toIndex + 1);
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
            copyIfPresent(record, fields, ReliableMessageAttributeKeys.DIGEST, ReliableMessageTraceLogKeys.DIGEST);
            copyIfPresent(record, fields, ReliableMessageAttributeKeys.MESSAGE_KEY, ReliableMessageTraceLogKeys.MESSAGE_KEY);
            copyIfPresent(record, fields, ReliableMessageAttributeKeys.TYPE, ReliableMessageTraceLogKeys.TYPE);
            copyIfPresent(record, fields, ReliableMessageAttributeKeys.SUBTYPE, ReliableMessageTraceLogKeys.SUBTYPE);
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

    /**
     * 批内按分区前缀派发业务记录。
     *
     * <p>ack/offset 的连续提交仍由 {@link BatchDispatchCoordinator} 负责；这里仅控制业务 listener
     * 是否可以进入，从框架层面兑现 BLOCK/RETRY_THEN_BLOCK 对同一分区后续消息的执行阻断语义。</p>
     */
    private final class BatchPartitionDispatcher {

        private final RegisteredListener registeredListener;
        private final List<TransportMessageRecord> records;
        private final LinkedBlockingQueue<RecordCompletion> completions;
        private final Map<PartitionCommitKey, PartitionDispatchQueue> queues = new LinkedHashMap<>();

        private BatchPartitionDispatcher(RegisteredListener registeredListener,
                                         List<TransportMessageRecord> records,
                                         LinkedBlockingQueue<RecordCompletion> completions) {
            this.registeredListener = registeredListener;
            this.records = records;
            this.completions = completions;
            for (int index = 0; index < records.size(); index++) {
                TransportMessageRecord record = records.get(index);
                PartitionCommitKey partitionKey = partitionKey(record);
                queues.computeIfAbsent(partitionKey, unused -> new PartitionDispatchQueue(partitionKey))
                        .add(index);
            }
        }

        private void dispatchInitialRecords() {
            queues.values().forEach(this::dispatchNext);
        }

        private void markCompleted(RecordCompletion completion) {
            PartitionDispatchQueue queue = queues.get(partitionKey(records.get(completion.index())));
            if (queue == null || queue.stopped()) {
                return;
            }
            if (completion.result().allowsFollowingDispatch()) {
                dispatchNext(queue);
                return;
            }
            // 当前分区已经出现不可越过的执行屏障，后续同分区记录只登记阻断结果，不再进入 listener。
            queue.stop();
            while (queue.hasNext()) {
                int blockedIndex = queue.poll();
                TransportMessageRecord blockedRecord = records.get(blockedIndex);
                completions.offer(new RecordCompletion(
                        blockedIndex,
                        partitionCommitGate.register(registeredListener.definition().getGroup(), blockedRecord),
                        RecordProcessResult.PREVIOUS_FAILURE_BLOCKED
                ));
            }
        }

        private void dispatchNext(PartitionDispatchQueue queue) {
            if (queue.stopped() || !queue.hasNext()) {
                return;
            }
            int index = queue.poll();
            TransportMessageRecord record = records.get(index);
            PartitionCommitKey partitionKey = partitionKey(record);
            PartitionExecutionLease executionLease = partitionExecutionGate.acquire(partitionKey);
            if (isDurableBlockActive(registeredListener, record)
                    || partitionCommitGate.shouldBlockDispatch(registeredListener.definition().getGroup(), record)) {
                executionLease.close();
                completions.offer(new RecordCompletion(index, null, RecordProcessResult.PREVIOUS_FAILURE_BLOCKED));
                return;
            }
            dispatchRecord(registeredListener,
                    record,
                    partitionCommitGate.register(registeredListener.definition().getGroup(), record),
                    executionLease,
                    index,
                    completions);
        }

        private PartitionCommitKey partitionKey(TransportMessageRecord record) {
            return new PartitionCommitKey(
                    registeredListener.definition().getGroup(),
                    record.topic(),
                    record.partition()
            );
        }
    }

    private static final class PartitionDispatchQueue {

        private final PartitionCommitKey partitionKey;
        private final Deque<Integer> indexes = new ArrayDeque<>();
        private boolean stopped;

        private PartitionDispatchQueue(PartitionCommitKey partitionKey) {
            this.partitionKey = partitionKey;
        }

        private void add(int index) {
            indexes.addLast(index);
        }

        private boolean hasNext() {
            return !indexes.isEmpty();
        }

        private int poll() {
            return indexes.removeFirst();
        }

        private boolean stopped() {
            return stopped;
        }

        private void stop() {
            this.stopped = true;
        }

        @SuppressWarnings("unused")
        private PartitionCommitKey partitionKey() {
            return partitionKey;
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
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.DIGEST, ReliableMessageTraceLogKeys.DIGEST);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.MESSAGE_KEY, ReliableMessageTraceLogKeys.MESSAGE_KEY);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.TYPE, ReliableMessageTraceLogKeys.TYPE);
        copyIfPresent(record, fields, ReliableMessageAttributeKeys.SUBTYPE, ReliableMessageTraceLogKeys.SUBTYPE);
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

    private static void copyIfPresent(TransportMessageRecord record,
                                      Map<String, String> target,
                                      AttributeKey<String> sourceKey,
                                      String targetKey) {
        String value = record.getAttribute(sourceKey);
        if (value != null && !value.isBlank()) {
            target.put(targetKey, value);
        }
    }

    private static String safeString(String value) {
        return value == null ? "" : value;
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

    /**
     * 消费业务处理期间持续刷新 claim 租约。
     * 如果续租失败，说明 claim 已被其他实例接管，当前线程后续不能再提交成功或放行 ack。
     */
    private static final class ClaimLeaseGuard implements AutoCloseable {

        private final ScheduledExecutorService scheduler;
        private final AtomicReference<CompletableFuture<?>> renewFutureRef;
        private final AtomicBoolean active;
        private final AtomicBoolean closed;

        private ClaimLeaseGuard(ScheduledExecutorService scheduler,
                                AtomicReference<CompletableFuture<?>> renewFutureRef,
                                AtomicBoolean active,
                                AtomicBoolean closed) {
            this.scheduler = scheduler;
            this.renewFutureRef = renewFutureRef;
            this.active = active;
            this.closed = closed;
        }

        private static ClaimLeaseGuard start(ConsumerStateStore consumerStateStore,
                                             String claimId,
                                             String claimOwner,
                                             Duration timeout) {
            if (timeout == null || timeout.isZero() || timeout.isNegative()) {
                return new ClaimLeaseGuard(null, new AtomicReference<>(), new AtomicBoolean(true), new AtomicBoolean(false));
            }
            long renewIntervalMillis = Math.max(100L, Math.min(timeout.toMillis() / 3L, 30_000L));
            AtomicBoolean active = new AtomicBoolean(true);
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "reliable-message-consumer-claim-renew");
                thread.setDaemon(true);
                return thread;
            });
            ClaimLeaseGuard leaseGuard = new ClaimLeaseGuard(scheduler, new AtomicReference<>(), active, new AtomicBoolean(false));
            leaseGuard.scheduleRenew(() -> {
                try {
                    boolean renewed = consumerStateStore.renewConsumerMessageClaim(claimId, claimOwner, Instant.now());
                    if (!renewed) {
                        active.set(false);
                    }
                } catch (Exception exception) {
                    active.set(false);
                }
            }, renewIntervalMillis);
            return leaseGuard;
        }

        private void scheduleRenew(Runnable renewAction, long renewIntervalMillis) {
            if (!active.get() || closed.get() || scheduler == null || scheduler.isShutdown()) {
                return;
            }
            // 每次续租都从当前已恢复的上下文重新提交，确保后续递归任务继续继承同一份 TTL/MDC 快照。
            CompletableFuture<Void> renewFuture = ReliableMessageAsyncOperations.runDelayed(
                    renewIntervalMillis, TimeUnit.MILLISECONDS, scheduler, () -> {
                        if (!active.get() || closed.get()) {
                            return;
                        }
                        renewAction.run();
                        if (active.get() && !closed.get()) {
                            scheduleRenew(renewAction, renewIntervalMillis);
                        }
                    });
            renewFutureRef.set(renewFuture);
        }

        private void assertActive() {
            if (!active.get()) {
                throw new IllegalStateException("消费 claim owner 已失效，当前处理线程停止提交结果");
            }
        }

        @Override
        public void close() {
            closed.set(true);
            Optional.ofNullable(renewFutureRef.get()).ifPresent(future -> future.cancel(true));
            if (scheduler != null) {
                scheduler.shutdownNow();
            }
        }
    }

    /**
     * 后台应用侧 retry 执行业务期间持续刷新 retry task 的 owner 租约。
     * 租约一旦丢失，当前实例不能再写 claim/retry/block 的终态，避免多实例重复执行业务后产生交叉提交。
     */
    private static final class RetryLeaseGuard implements AutoCloseable {

        private final ScheduledExecutorService scheduler;
        private final AtomicReference<CompletableFuture<?>> renewFutureRef;
        private final AtomicBoolean active;
        private final AtomicBoolean closed;

        private RetryLeaseGuard(ScheduledExecutorService scheduler,
                                AtomicReference<CompletableFuture<?>> renewFutureRef,
                                AtomicBoolean active,
                                AtomicBoolean closed) {
            this.scheduler = scheduler;
            this.renewFutureRef = renewFutureRef;
            this.active = active;
            this.closed = closed;
        }

        private static RetryLeaseGuard start(ConsumerStateStore consumerStateStore,
                                             String retryId,
                                             String retryOwner,
                                             Duration timeout) {
            if (timeout == null || timeout.isZero() || timeout.isNegative()) {
                return new RetryLeaseGuard(null, new AtomicReference<>(), new AtomicBoolean(true), new AtomicBoolean(false));
            }
            long renewIntervalMillis = Math.max(100L, Math.min(timeout.toMillis() / 3L, 30_000L));
            AtomicBoolean active = new AtomicBoolean(true);
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "reliable-message-consumer-retry-renew");
                thread.setDaemon(true);
                return thread;
            });
            RetryLeaseGuard leaseGuard = new RetryLeaseGuard(scheduler, new AtomicReference<>(), active, new AtomicBoolean(false));
            leaseGuard.scheduleRenew(() -> {
                try {
                    boolean renewed = consumerStateStore.renewConsumerRetry(retryId, retryOwner, Instant.now());
                    if (!renewed) {
                        active.set(false);
                    }
                } catch (Exception exception) {
                    active.set(false);
                }
            }, renewIntervalMillis);
            return leaseGuard;
        }

        private void scheduleRenew(Runnable renewAction, long renewIntervalMillis) {
            if (!active.get() || closed.get() || scheduler == null || scheduler.isShutdown()) {
                return;
            }
            // 每次续租都从当前已恢复的上下文重新提交，确保后续递归任务继续继承同一份 TTL/MDC 快照。
            CompletableFuture<Void> renewFuture = ReliableMessageAsyncOperations.runDelayed(
                    renewIntervalMillis, TimeUnit.MILLISECONDS, scheduler, () -> {
                        if (!active.get() || closed.get()) {
                            return;
                        }
                        renewAction.run();
                        if (active.get() && !closed.get()) {
                            scheduleRenew(renewAction, renewIntervalMillis);
                        }
                    });
            renewFutureRef.set(renewFuture);
        }

        private boolean isActive() {
            return active.get();
        }

        private void assertActive() {
            if (!active.get()) {
                throw new RetryLeaseLostException("应用侧 retry owner 已失效，当前处理线程停止提交结果");
            }
        }

        @Override
        public void close() {
            closed.set(true);
            Optional.ofNullable(renewFutureRef.get()).ifPresent(future -> future.cancel(true));
            if (scheduler != null) {
                scheduler.shutdownNow();
            }
        }
    }

    private static final class RetryLeaseLostException extends RuntimeException {

        private RetryLeaseLostException(String message) {
            super(message);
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
     * 运行时级分区执行门闩。
     *
     * <p>批内前缀派发只能约束同一次 {@code handleBatch}，不同 provider 可能并发回调多个 batch。
     * 这里在业务 listener 入口前再做一次同 group/topic/partition 串行化，确保 BLOCK/RETRY_THEN_BLOCK
     * 的“后序业务不提前执行”语义不会被并发回调绕开。</p>
     */
    private static final class PartitionExecutionGate {

        private final Map<PartitionCommitKey, Semaphore> semaphores = new ConcurrentHashMap<>();

        private PartitionExecutionLease acquire(PartitionCommitKey partitionKey) {
            Semaphore semaphore = semaphores.computeIfAbsent(partitionKey, unused -> new Semaphore(1));
            semaphore.acquireUninterruptibly();
            return new PartitionExecutionLease(partitionKey, semaphore, semaphores);
        }
    }

    private static final class PartitionExecutionLease implements AutoCloseable {

        private final PartitionCommitKey partitionKey;
        private final Semaphore semaphore;
        private final Map<PartitionCommitKey, Semaphore> semaphores;
        private final AtomicBoolean closed = new AtomicBoolean(false);

        private PartitionExecutionLease(PartitionCommitKey partitionKey,
                                        Semaphore semaphore,
                                        Map<PartitionCommitKey, Semaphore> semaphores) {
            this.partitionKey = partitionKey;
            this.semaphore = semaphore;
            this.semaphores = semaphores;
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            semaphore.release();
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
                    && (firstUnresolved == null || state.sequence() < firstUnresolved.sequence())
                    && !hasEarlierBarrier(state.sequence());
            RecordProcessResult blockerResult = firstUnresolved == null ? result : firstUnresolved.result();
            return new RecordCommitDecision(result, commitEligible, blockerResult);
        }

        private boolean hasEarlierBarrier(long sequence) {
            return positions.values().stream()
                    .anyMatch(positionState -> positionState.sequence() < sequence
                            && positionState.lifecycle() == PositionLifecycle.ACKABLE_PENDING
                            && positionState.result().barrierAfterCommit());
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
        SUCCESS(true, false, "0", "success"),
        CONFIRM_PENDING(true, false, "reliable-message.consume-confirm", "confirm_pending"),
        DUPLICATE(true, false, "reliable-message.duplicate", "duplicate"),
        PARKED(true, false, "reliable-message.parked", "parked"),
        PARKED_DUPLICATE(true, false, "reliable-message.parked", "parked_duplicate"),
        RETRY_HANDOFF(true, true, "reliable-message.retry-handoff", "retry_handoff"),
        IN_PROGRESS(false, false, "reliable-message.in_progress", "in_progress"),
        PREVIOUS_FAILURE_BLOCKED(false, false, "reliable-message.previous-failure-blocked", "previous_failure_blocked"),
        CLAIM_OWNER_LOST(false, false, "reliable-message.claim-owner-lost", "claim_owner_lost"),
        DECODE_FAIL(false, false, "reliable-message.decode", "decode_fail"),
        HANDLE_FAIL(false, false, "reliable-message.handle", "handle_fail"),
        CONSUME_FAIL(false, false, "reliable-message.consume", "consume_fail");

        private final boolean ackable;
        private final boolean barrierAfterCommit;
        private final String code;
        private final String observationResult;

        RecordProcessResult(boolean ackable, boolean barrierAfterCommit, String code, String observationResult) {
            this.ackable = ackable;
            this.barrierAfterCommit = barrierAfterCommit;
            this.code = code;
            this.observationResult = observationResult;
        }

        private boolean ackable() {
            return ackable;
        }

        private boolean barrierAfterCommit() {
            return barrierAfterCommit;
        }

        private String code() {
            return code;
        }

        private String observationResult() {
            return observationResult;
        }

        private boolean allowsFollowingDispatch() {
            return this == SUCCESS
                    || this == CONFIRM_PENDING
                    || this == DUPLICATE
                    || this == PARKED
                    || this == PARKED_DUPLICATE;
        }
    }

    private String extractDigest(TransportMessageRecord record) {
        String digest = record.getAttribute(ReliableMessageAttributeKeys.DIGEST);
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
