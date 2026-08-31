package org.dw.reliablemessage.core.consumer.commit;

import org.dw.reliablemessage.core.consumer.RecordProcessResult;

/**
 * 单个分区位置的提交状态。
 */
final class PositionState {

    private final long sequence;

    private PositionLifecycle lifecycle = PositionLifecycle.REGISTERED;

    private RecordProcessResult result = RecordProcessResult.SUCCESS;

    PositionState(long sequence) {
        this.sequence = sequence;
    }

    long sequence() {
        return sequence;
    }

    PositionLifecycle lifecycle() {
        return lifecycle;
    }

    RecordProcessResult result() {
        return result;
    }

    void apply(RecordProcessResult result) {
        this.result = result;
        this.lifecycle = result.ackable() ? PositionLifecycle.ACKABLE_PENDING : PositionLifecycle.UNRESOLVED_FAIL;
    }

}
