package org.dw.reliablemessage.core.consumer.commit;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import org.dw.reliablemessage.core.consumer.RecordProcessResult;

/**
 * 以“同一分区首次被框架看到的顺序”维护未提交记录状态， 这样跨 batch 也不会把后续成功记录提交到前面失败记录之后。
 */
public final class PartitionCommitState {

    private long nextSequence = 1L;

    private final Map<TransportRecordPosition, PositionState> positions = new HashMap<>();

    private final TreeMap<Long, PositionState> unresolvedBySequence = new TreeMap<>();

    public synchronized RecordCommitToken register(PartitionCommitKey partitionKey, TransportRecordPosition position) {
        PositionState state = positions.computeIfAbsent(position, unused -> new PositionState(nextSequence++));
        return new RecordCommitToken(partitionKey, position, state.sequence());
    }

    public synchronized boolean shouldBlockDispatch(TransportRecordPosition position) {
        if (unresolvedBySequence.isEmpty()) {
            return false;
        }
        PositionState existing = positions.get(position);
        long blockerSequence = unresolvedBySequence.firstKey();
        return existing == null || existing.sequence() != blockerSequence;
    }

    public synchronized RecordCommitDecision complete(TransportRecordPosition position, long sequence,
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
        PositionState firstUnresolved = unresolvedBySequence.isEmpty() ? null
                : unresolvedBySequence.firstEntry().getValue();
        boolean commitEligible = result.ackable()
                && (firstUnresolved == null || state.sequence() < firstUnresolved.sequence())
                && !hasEarlierBarrier(state.sequence());
        RecordProcessResult blockerResult = firstUnresolved == null ? result : firstUnresolved.result();
        return new RecordCommitDecision(result, commitEligible, blockerResult);
    }

    private boolean hasEarlierBarrier(long sequence) {
        return positions.values()
            .stream()
            .anyMatch(positionState -> positionState.sequence() < sequence
                    && positionState.lifecycle() == PositionLifecycle.ACKABLE_PENDING
                    && positionState.result().barrierAfterCommit());
    }

    public synchronized boolean markCommitted(TransportRecordPosition position) {
        PositionState removed = positions.remove(position);
        if (removed != null && removed.lifecycle() == PositionLifecycle.UNRESOLVED_FAIL) {
            unresolvedBySequence.remove(removed.sequence());
        }
        return positions.isEmpty();
    }

    public synchronized boolean hasUnresolvedFailure() {
        return !unresolvedBySequence.isEmpty();
    }

}
