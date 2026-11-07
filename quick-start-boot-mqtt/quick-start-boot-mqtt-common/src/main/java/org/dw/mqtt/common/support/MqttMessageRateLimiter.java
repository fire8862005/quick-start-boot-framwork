package org.dw.mqtt.common.support;

import java.util.function.LongSupplier;

/**
 * 每个入站客户端独立使用的秒级固定窗口限流器。
 */
public final class MqttMessageRateLimiter {

    private final LongSupplier nanoTime;

    private long windowSecond = Long.MIN_VALUE;

    private int count;

    public MqttMessageRateLimiter() {
        this(System::nanoTime);
    }

    MqttMessageRateLimiter(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    public synchronized boolean tryAcquire(int max) {
        if (max <= 0) {
            return true;
        }
        long currentSecond = Math.floorDiv(nanoTime.getAsLong(), 1_000_000_000L);
        // 窗口切换和计数必须一起更新，避免并发重置丢失已接收的消息。
        if (currentSecond != windowSecond) {
            windowSecond = currentSecond;
            count = 0;
        }
        if (count >= max) {
            return false;
        }
        count++;
        return true;
    }

}
