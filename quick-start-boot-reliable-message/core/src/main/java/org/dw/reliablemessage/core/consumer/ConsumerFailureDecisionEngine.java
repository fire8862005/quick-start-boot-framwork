package org.dw.reliablemessage.core.consumer;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;

/**
 * 集中封装消费失败策略，避免 orchestrator 在多个 catch 分支里散落策略判断。
 */
class ConsumerFailureDecisionEngine {

    ConsumerFailureDecision decide(ConsumerFailurePolicy failurePolicy,
                                   ConsumerRetryOptions retryOptions,
                                   int currentAttempt) {
        ConsumerFailurePolicy policy = failurePolicy == null ? ConsumerFailurePolicy.BLOCK : failurePolicy;
        ConsumerRetryOptions options = retryOptions == null ? ConsumerRetryOptions.defaults() : retryOptions;
        if (policy == ConsumerFailurePolicy.RETRY_THEN_BLOCK || policy == ConsumerFailurePolicy.RETRY_THEN_PARK) {
            if (currentAttempt < options.maxAttempts()) {
                int nextAttempt = currentAttempt + 1;
                return ConsumerFailureDecision.scheduleRetry(nextAttempt, calculateBackoff(options, nextAttempt));
            }
            return policy == ConsumerFailurePolicy.RETRY_THEN_BLOCK
                    ? ConsumerFailureDecision.block()
                    : ConsumerFailureDecision.parkAndAdvance();
        }
        if (policy == ConsumerFailurePolicy.PARK_AND_ADVANCE) {
            return ConsumerFailureDecision.parkAndAdvance();
        }
        return ConsumerFailureDecision.block();
    }

    private Duration calculateBackoff(ConsumerRetryOptions options, int nextAttempt) {
        double multiplierPower = Math.pow(options.multiplier(), Math.max(0, nextAttempt - 2));
        long calculatedMillis = Math.round(options.initialBackoff().toMillis() * multiplierPower);
        long cappedMillis = Math.min(calculatedMillis, options.maxBackoff().toMillis());
        return Duration.ofMillis(Math.max(1L, cappedMillis));
    }
}
