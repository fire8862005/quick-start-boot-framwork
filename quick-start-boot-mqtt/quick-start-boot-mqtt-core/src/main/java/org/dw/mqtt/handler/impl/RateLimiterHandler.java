package org.dw.mqtt.handler.impl;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.mqtt.handler.MQTTContext;
import org.dw.mqtt.handler.MQTTHandler;
import org.dw.mqtt.message.MQTTMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 消息限流处理器
 * 用于限制消息的处理速率
 */
public class RateLimiterHandler implements MQTTHandler {
    
    private static final Logger log = LoggerFactory.getLogger(RateLimiterHandler.class);
    
    private final int maxMessagesPerSecond;
    private final AtomicInteger currentCount = new AtomicInteger(0);
    private final AtomicLong lastResetTime = new AtomicLong(System.currentTimeMillis());

    public RateLimiterHandler(int maxMessagesPerSecond) {
        this.maxMessagesPerSecond = maxMessagesPerSecond;
    }

    @Override
    public void handle(MQTTMessage message, MQTTContext ctx) throws Exception {
        // 检查是否需要重置计数器
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastResetTime.get() >= 1000) {
            currentCount.set(0);
            lastResetTime.set(currentTime);
        }

        // 检查是否超过限制
        if (currentCount.incrementAndGet() > maxMessagesPerSecond) {
            log.warn("Message rate limit exceeded: {} messages per second", maxMessagesPerSecond);
            return; // 中断处理链
        }

        // 继续处理
        ctx.fireNext(message);
    }

    @Override
    public String getName() {
        return "rateLimiter";
    }
} 