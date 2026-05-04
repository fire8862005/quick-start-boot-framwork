package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;
import org.junit.jupiter.api.Test;

/**
 * 消费失败决策测试。
 */
class ConsumerFailureDecisionEngineTest {

    private final ConsumerFailureDecisionEngine decisionEngine = new ConsumerFailureDecisionEngine();

    @Test
    void shouldKeepExistingFailurePoliciesWithoutSchedulingRetry() {
        assertThat(decisionEngine.decide(ConsumerFailurePolicy.BLOCK, retryOptions(), 1).action())
                .isEqualTo(ConsumerFailureDecision.Action.BLOCK);
        assertThat(decisionEngine.decide(ConsumerFailurePolicy.PARK_AND_ADVANCE, retryOptions(), 1).action())
                .isEqualTo(ConsumerFailureDecision.Action.PARK_AND_ADVANCE);
    }

    @Test
    void shouldScheduleRetryBeforeAttemptsExhausted() {
        ConsumerFailureDecision decision = decisionEngine.decide(
                ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                retryOptions(),
                1);

        assertThat(decision.action()).isEqualTo(ConsumerFailureDecision.Action.SCHEDULE_RETRY);
        assertThat(decision.nextAttempt()).isEqualTo(2);
        assertThat(decision.nextBackoff()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void shouldFallbackToTerminalPolicyAfterRetryExhausted() {
        assertThat(decisionEngine.decide(ConsumerFailurePolicy.RETRY_THEN_BLOCK, retryOptions(), 3).action())
                .isEqualTo(ConsumerFailureDecision.Action.BLOCK);
        assertThat(decisionEngine.decide(ConsumerFailurePolicy.RETRY_THEN_PARK, retryOptions(), 3).action())
                .isEqualTo(ConsumerFailureDecision.Action.PARK_AND_ADVANCE);
    }

    @Test
    void shouldCapExponentialBackoffAtMaxBackoff() {
        ConsumerRetryOptions options = new ConsumerRetryOptions(10, Duration.ofSeconds(5), 3.0d, Duration.ofSeconds(30));

        assertThat(decisionEngine.decide(ConsumerFailurePolicy.RETRY_THEN_BLOCK, options, 3).nextBackoff())
                .isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void shouldCalculateExponentialBackoffSequence() {
        assertThat(decisionEngine.decide(ConsumerFailurePolicy.RETRY_THEN_BLOCK, retryOptions(), 1).nextBackoff())
                .isEqualTo(Duration.ofSeconds(1));
        assertThat(decisionEngine.decide(ConsumerFailurePolicy.RETRY_THEN_BLOCK, retryOptions(), 2).nextBackoff())
                .isEqualTo(Duration.ofSeconds(2));
        assertThat(decisionEngine.decide(ConsumerFailurePolicy.RETRY_THEN_BLOCK,
                        new ConsumerRetryOptions(5, Duration.ofSeconds(1), 2.0d, Duration.ofSeconds(30)), 3).nextBackoff())
                .isEqualTo(Duration.ofSeconds(4));
    }

    private ConsumerRetryOptions retryOptions() {
        return new ConsumerRetryOptions(3, Duration.ofSeconds(1), 2.0d, Duration.ofSeconds(30));
    }
}
