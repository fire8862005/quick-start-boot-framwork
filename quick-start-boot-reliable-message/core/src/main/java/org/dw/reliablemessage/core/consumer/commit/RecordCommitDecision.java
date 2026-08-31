package org.dw.reliablemessage.core.consumer.commit;

import org.dw.reliablemessage.core.consumer.RecordProcessResult;

/**
 * 单条记录完成后对连续 ack 的影响。
 */
public record RecordCommitDecision(RecordProcessResult result, boolean commitEligible,
        RecordProcessResult blockerResult) {
}
