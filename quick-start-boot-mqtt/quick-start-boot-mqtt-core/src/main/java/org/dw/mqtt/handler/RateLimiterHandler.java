package org.dw.mqtt.handler;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.mqtt.message.MQTTMessage;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.ChainHandler;

/**
 * 消息限流处理器
 * 用于限制消息的处理速率
 */
@Slf4j
@Component
public class RateLimiterHandler implements ChainHandler<MQTTMessage> {

    private final int maxMessagesPerSecond;
    private final AtomicInteger currentCount = new AtomicInteger(0);
    private final AtomicLong lastResetTime = new AtomicLong(System.currentTimeMillis());

    public RateLimiterHandler(int maxMessagesPerSecond) {
        this.maxMessagesPerSecond = maxMessagesPerSecond;
    }

    @Override
    public boolean canHandled(MQTTMessage message) {
        // 检查是否需要重置计数器
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastResetTime.get() >= 1000) {
            currentCount.set(0);
            lastResetTime.set(currentTime);
        }

        // 检查是否超过限制
        if (currentCount.incrementAndGet() > maxMessagesPerSecond) {
            log.warn("Message rate limit exceeded: {} messages per second", maxMessagesPerSecond);
            // 中断处理链
            return false;
        }
        return true;
    }

    @Override
    public void handler(MQTTMessage message) {
        log.info("Received message: topic={}, payload={}", message.getTopic(), message.getPayload());
    }

    @Override
    public String mark() {
        return "MQTTV3";
    }

    @Override
    public int getOrder() {
        return 300;
    }
} 