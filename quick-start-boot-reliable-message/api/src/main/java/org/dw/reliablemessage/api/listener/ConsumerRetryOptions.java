package org.dw.reliablemessage.api.listener;

import java.time.Duration;

/**
 * 消费失败应用侧重试配置。
 *
 * @param maxAttempts    总尝试次数，包含首次业务处理
 * @param initialBackoff 首次重试前的等待时间
 * @param multiplier     指数退避倍率
 * @param maxBackoff     单次重试等待上限
 */
public record ConsumerRetryOptions(
        int maxAttempts,
        Duration initialBackoff,
        double multiplier,
        Duration maxBackoff
) {

    private static final ConsumerRetryOptions DEFAULTS = new ConsumerRetryOptions(
            3,
            Duration.ofSeconds(1),
            2.0d,
            Duration.ofSeconds(30)
    );

    public ConsumerRetryOptions {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts 必须大于等于 1，当前值=" + maxAttempts);
        }
        if (initialBackoff == null || initialBackoff.isZero() || initialBackoff.isNegative()) {
            throw new IllegalArgumentException("initialBackoff 必须大于 0，当前值=" + initialBackoff);
        }
        if (multiplier <= 0.0d) {
            throw new IllegalArgumentException("multiplier 必须大于 0，当前值=" + multiplier);
        }
        if (maxBackoff == null || maxBackoff.isZero() || maxBackoff.isNegative()) {
            throw new IllegalArgumentException("maxBackoff 必须大于 0，当前值=" + maxBackoff);
        }
    }

    public static ConsumerRetryOptions defaults() {
        return DEFAULTS;
    }
}
