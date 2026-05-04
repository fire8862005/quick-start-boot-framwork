package org.dw.reliablemessage.core.consumer;

import java.time.Duration;

/**
 * 消费失败后的运行时决策。
 */
record ConsumerFailureDecision(
        Action action,
        int nextAttempt,
        Duration nextBackoff
) {

    enum Action {
        BLOCK,
        PARK_AND_ADVANCE,
        SCHEDULE_RETRY
    }

    static ConsumerFailureDecision block() {
        return new ConsumerFailureDecision(Action.BLOCK, 0, Duration.ZERO);
    }

    static ConsumerFailureDecision parkAndAdvance() {
        return new ConsumerFailureDecision(Action.PARK_AND_ADVANCE, 0, Duration.ZERO);
    }

    static ConsumerFailureDecision scheduleRetry(int nextAttempt, Duration nextBackoff) {
        return new ConsumerFailureDecision(Action.SCHEDULE_RETRY, nextAttempt, nextBackoff);
    }
}
