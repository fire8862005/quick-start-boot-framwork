package org.dw.reliablemessage.core.consumer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.store.model.ConsumerBlockRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitRecord;
import org.dw.reliablemessage.api.store.model.ConsumerCommitState;
import org.dw.reliablemessage.core.consumer.commit.PartitionCommitKey;
import org.dw.reliablemessage.core.consumer.commit.PartitionCommitState;
import org.dw.reliablemessage.core.consumer.commit.RecordCommitDecision;
import org.dw.reliablemessage.core.consumer.commit.RecordCommitToken;
import org.dw.reliablemessage.core.consumer.commit.RecordCompletion;
import org.dw.reliablemessage.core.consumer.commit.TransportRecordPosition;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageAsyncOperations;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.support.ReliableMessageTraceEventLogger;
import org.dw.reliablemessage.core.transport.TransportAcknowledgment;
import org.dw.reliablemessage.core.transport.TransportConsumerPosition;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.core.transport.TransportTopicPartition;

/**
 * 批次派发与连续区间 ack 协调器，持有跨批次的分区提交和执行门闩状态。
 */
final class ContiguousAckCoordinator {

    private final ConsumerBlockStore consumerBlockStore;

    private final ConsumerCommitLedger consumerCommitLedger;

    private final ConsumerOffsetStore consumerOffsetStore;

    private final ReliableMessageRecordFactory recordFactory;

    private final ExecutorService businessExecutor;

    private final long pollTimeoutMillis;

    private final int batchCommitSize;

    private final ReliableMessageTraceContextBridge traceContextBridge;

    private final ConsumerRecordProcessor recordProcessor;

    private final ConsumerLifecycleManager lifecycleManager;

    private final PartitionCommitGate partitionCommitGate = new PartitionCommitGate();

    private final PartitionExecutionGate partitionExecutionGate = new PartitionExecutionGate();

    ContiguousAckCoordinator(ConsumerBlockStore consumerBlockStore, ConsumerCommitLedger consumerCommitLedger,
            ConsumerOffsetStore consumerOffsetStore, ReliableMessageRecordFactory recordFactory,
            ExecutorService businessExecutor, long pollTimeoutMillis, int batchCommitSize,
            ReliableMessageTraceContextBridge traceContextBridge, ConsumerRecordProcessor recordProcessor,
            ConsumerLifecycleManager lifecycleManager) {
        this.consumerBlockStore = consumerBlockStore;
        this.consumerCommitLedger = consumerCommitLedger;
        this.consumerOffsetStore = consumerOffsetStore;
        this.recordFactory = recordFactory;
        this.businessExecutor = businessExecutor;
        this.pollTimeoutMillis = pollTimeoutMillis;
        this.batchCommitSize = batchCommitSize;
        this.traceContextBridge = traceContextBridge;
        this.recordProcessor = recordProcessor;
        this.lifecycleManager = lifecycleManager;
    }

    void handleBatch(RegisteredListener registeredListener, TransportMessageBatch batch) {
        List<TransportMessageRecord> records = batch.records();
        if (records == null || records.isEmpty()) {
            return;
        }
        // 真正的 ack/offset 提交必须留在消费线程执行，
        // 业务线程回传“该索引的处理结果”，由这里统一做连续区间提交。
        BatchDispatchCoordinator dispatchCoordinator = new BatchDispatchCoordinator(registeredListener, records,
                batch.acknowledgment());
        LinkedBlockingQueue<RecordCompletion> completions = new LinkedBlockingQueue<>();
        // 同一 group/topic/partition 内只派发当前前缀记录，避免前序 BLOCK/RETRY_HANDOFF 后，
        // 后续记录已经进入业务 listener 产生副作用；不同分区仍可并发推进。
        BatchPartitionDispatcher partitionDispatcher = new BatchPartitionDispatcher(registeredListener, records,
                completions);
        partitionDispatcher.dispatchInitialRecords();
        awaitBatchCompletion(records.size(), completions, dispatchCoordinator, partitionDispatcher);
    }

    private boolean isDurableBlockActive(RegisteredListener registeredListener, TransportMessageRecord record) {
        try {
            java.util.Optional<ConsumerBlockRecord> blockRecord = consumerBlockStore.findBlockingConsumerBlockRecord(
                    registeredListener.definition().getId(), registeredListener.definition().getGroup(), record.topic(),
                    record.partition());
            return blockRecord != null && blockRecord.isPresent();
        }
        catch (Exception exception) {
            ReliableMessageTraceEventLogger.error(
                    "rm.consume.block_lookup_fail", ConsumerTraceFields.receive(registeredListener, record,
                            "reliable-message.block.lookup", "block lookup failed"),
                    "查询消费持久化阻断记录失败，当前投递保持阻断", exception);
            return true;
        }
    }

    private void dispatchRecord(RegisteredListener registeredListener, TransportMessageRecord record,
            RecordCommitToken commitToken, PartitionExecutionLease executionLease, int index,
            LinkedBlockingQueue<RecordCompletion> completions) {
        ListenerRuntimeState runtimeState = lifecycleManager.runtimeState(registeredListener.definition().getId());
        runtimeState.incrementInflight();
        CompletableFuture<RecordProcessResult> future;
        try {
            future = ReliableMessageAsyncOperations.supply(businessExecutor,
                    () -> recordProcessor.processRecord(registeredListener, record));
        }
        catch (RejectedExecutionException rejectedExecutionException) {
            runtimeState.decrementInflight();
            executionLease.close();
            handleDispatchRejected(registeredListener, record, rejectedExecutionException);
            completions.offer(new RecordCompletion(index, commitToken, RecordProcessResult.CONSUME_FAIL));
            return;
        }
        lifecycleManager.trackInFlight(future);
        future.whenComplete((processResult, throwable) -> {
            lifecycleManager.completeInFlight(future);
            runtimeState.decrementInflight();
            executionLease.close();
            completions.offer(new RecordCompletion(index, commitToken,
                    throwable == null && processResult != null ? processResult : RecordProcessResult.CONSUME_FAIL));
        });
    }

    private void handleDispatchRejected(RegisteredListener registeredListener, TransportMessageRecord record,
            RejectedExecutionException rejectedExecutionException) {
        String code = "reliable-message.consume";
        String result = "business-executor-rejected";
        try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge
            .openScope(record.attributes())) {
            ReliableMessageTraceEventLogger.error("rm.consume.dispatch_rejected",
                    ConsumerTraceFields.receive(registeredListener, record, code, result), "可靠消息业务线程池已满，本次投递转为消费失败",
                    rejectedExecutionException);
            recordProcessor.saveConsumerWorkRecord(registeredListener, record, null, Instant.now(), code, result);
        }
    }

    private void awaitBatchCompletion(int expectedRecords, LinkedBlockingQueue<RecordCompletion> completions,
            BatchDispatchCoordinator dispatchCoordinator, BatchPartitionDispatcher partitionDispatcher) {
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
            }
            catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void refreshBlockedPartitions(RegisteredListener registeredListener) {
        Set<Integer> blockedPartitions = partitionCommitGate.snapshotBlockedPartitions(
                registeredListener.definition().getGroup(), registeredListener.definition().getTopic());
        lifecycleManager.runtimeState(registeredListener.definition().getId())
            .retainBlockedPartitions(blockedPartitions);
    }

    private void saveOffsets(String group, Map<TransportTopicPartition, TransportConsumerPosition> offsets) {
        offsets.forEach((topicPartition, position) -> consumerOffsetStore
            .saveOffset(recordFactory.buildConsumerOffsetRecord(topicPartition.topic(), topicPartition.partition(),
                    group, position == null ? null : position.offset(), position == null ? null : position.cursor())));
    }

    private void saveOffsetsAndMarkCommits(String group,
            Map<TransportTopicPartition, TransportConsumerPosition> offsets,
            Map<TransportTopicPartition, ConsumerCommitRecord> commitRecords) {
        offsets.forEach((topicPartition, position) -> {
            consumerOffsetStore.saveOffset(
                    recordFactory.buildConsumerOffsetRecord(topicPartition.topic(), topicPartition.partition(), group,
                            position == null ? null : position.offset(), position == null ? null : position.cursor()));
            ConsumerCommitRecord commitRecord = commitRecords.get(topicPartition);
            if (commitRecord != null) {
                consumerCommitLedger.markConsumerCommitOffsetSaved(commitRecord.id(), Instant.now());
            }
        });
    }

    ConsumerCommitRecord buildConsumerCommitRecord(String group, TransportTopicPartition topicPartition,
            TransportConsumerPosition position) {
        Instant now = Instant.now();
        Long offset = position == null ? null : position.offset();
        String cursor = position == null ? null : position.cursor();
        String attemptId = UUID.randomUUID().toString();
        return new ConsumerCommitRecord(
                topicPartition.topic() + "-" + topicPartition.partition() + "-" + group + "-"
                        + commitPositionIdPart(offset, cursor) + "-attempt-" + attemptId,
                topicPartition.topic(), topicPartition.partition(), group, offset, cursor, ConsumerCommitState.PENDING,
                now, now, null, null);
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
        }
        catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256 摘要算法", ex);
        }
    }

    ExecutorService businessExecutor() {
        return businessExecutor;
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

        private BatchDispatchCoordinator(RegisteredListener registeredListener, List<TransportMessageRecord> records,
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
                TransportTopicPartition topicPartition = new TransportTopicPartition(record.topic(),
                        record.partition());
                TransportConsumerPosition position = new TransportConsumerPosition(
                        record.offset() == null ? null : record.offset() + 1, record.cursor());
                offsets.put(topicPartition, position);
                committedRecords.add(record);
            }
            offsets.forEach((topicPartition, position) -> {
                ConsumerCommitRecord commitRecord = buildConsumerCommitRecord(groupId, topicPartition, position);
                consumerCommitLedger.saveConsumerCommitRecord(commitRecord);
                commitRecords.put(topicPartition, commitRecord);
            });
            if (toIndex >= records.size() - 1) {
                acknowledgment.acknowledgeAll();
            }
            else if (acknowledgment.supportsPrefixAcknowledge()) {
                acknowledgment.acknowledgePrefix(toIndex);
            }
            else {
                throw new IllegalStateException("当前 provider 不支持批内前缀 ack，但框架需要提交批次前缀");
            }
            commitRecords.values()
                .forEach(
                        commitRecord -> consumerCommitLedger.markConsumerCommitAcked(commitRecord.id(), Instant.now()));
            saveOffsetsAndMarkCommits(groupId, offsets, commitRecords);
            committedRecords.forEach(record -> partitionCommitGate.markCommitted(groupId, record));
            // 只有当 transport ack 和框架 offset 持久化都成功后，才输出 committed 事件，
            // 避免观测平台出现“日志说已提交，但实际提交失败”的假阳性。
            for (TransportMessageRecord record : committedRecords) {
                try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge
                    .openScope(record.attributes())) {
                    ReliableMessageTraceEventLogger.info("rm.consume.ack_committed",
                            ConsumerTraceFields.ack(registeredListener, record, groupId), "可靠消息消费 ack/offset 已提交");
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
            return nextReadyIndex < decisions.length && decisions[nextReadyIndex] != null
                    && !decisions[nextReadyIndex].commitEligible();
        }

        private void logBlockedRecord(int blockedIndex) {
            if (blockedIndex < 0 || blockedIndex >= records.size() || blockedIndex == blockedIndexLogged) {
                return;
            }
            TransportMessageRecord blockedRecord = records.get(blockedIndex);
            RecordCommitDecision blockedDecision = decisions[blockedIndex];
            RecordProcessResult blockedResult = blockedDecision == null ? RecordProcessResult.CONSUME_FAIL
                    : blockedDecision.blockerResult();
            try (ReliableMessageTraceContextBridge.TraceScope traceScope = traceContextBridge
                .openScope(blockedRecord.attributes())) {
                ReliableMessageTraceEventLogger.warn("rm.consume.blocked",
                        ConsumerTraceFields.blocked(registeredListener, blockedRecord, groupId, blockedResult),
                        "可靠消息消费结果阻断了连续区间 ack 提交");
            }
            lifecycleManager.runtimeState(registeredListener.definition().getId())
                .markBlocked(new ListenerBlockedSnapshot(blockedResult.code(), blockedRecord.topic(),
                        blockedRecord.partition(), blockedRecord.offset(), ConsumerTraceFields.digest(blockedRecord),
                        Instant.now()));
            blockedIndexLogged = blockedIndex;
        }

    }

    /**
     * 批内按分区前缀派发业务记录。
     *
     * <p>
     * ack/offset 的连续提交仍由 {@link BatchDispatchCoordinator} 负责；这里仅控制业务 listener
     * 是否可以进入，从框架层面兑现 BLOCK/RETRY_THEN_BLOCK 对同一分区后续消息的执行阻断语义。
     * </p>
     */
    private final class BatchPartitionDispatcher {

        private final RegisteredListener registeredListener;

        private final List<TransportMessageRecord> records;

        private final LinkedBlockingQueue<RecordCompletion> completions;

        private final Map<PartitionCommitKey, PartitionDispatchQueue> queues = new LinkedHashMap<>();

        private BatchPartitionDispatcher(RegisteredListener registeredListener, List<TransportMessageRecord> records,
                LinkedBlockingQueue<RecordCompletion> completions) {
            this.registeredListener = registeredListener;
            this.records = records;
            this.completions = completions;
            for (int index = 0; index < records.size(); index++) {
                TransportMessageRecord record = records.get(index);
                PartitionCommitKey partitionKey = partitionKey(record);
                queues.computeIfAbsent(partitionKey, unused -> new PartitionDispatchQueue(partitionKey)).add(index);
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
                completions.offer(new RecordCompletion(blockedIndex,
                        partitionCommitGate.register(registeredListener.definition().getGroup(), blockedRecord),
                        RecordProcessResult.PREVIOUS_FAILURE_BLOCKED));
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
            dispatchRecord(registeredListener, record,
                    partitionCommitGate.register(registeredListener.definition().getGroup(), record), executionLease,
                    index, completions);
        }

        private PartitionCommitKey partitionKey(TransportMessageRecord record) {
            return new PartitionCommitKey(registeredListener.definition().getGroup(), record.topic(),
                    record.partition());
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

    private static final class PartitionCommitGate {

        private final Map<PartitionCommitKey, PartitionCommitState> states = new ConcurrentHashMap<>();

        private boolean shouldBlockDispatch(String groupId, TransportMessageRecord record) {
            PartitionCommitState state = states
                .get(new PartitionCommitKey(groupId, record.topic(), record.partition()));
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
     * <p>
     * 批内前缀派发只能约束同一次 {@code handleBatch}，不同 provider 可能并发回调多个 batch。 这里在业务 listener
     * 入口前再做一次同 group/topic/partition 串行化，确保 BLOCK/RETRY_THEN_BLOCK
     * 的“后序业务不提前执行”语义不会被并发回调绕开。
     * </p>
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

        private PartitionExecutionLease(PartitionCommitKey partitionKey, Semaphore semaphore,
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

}
