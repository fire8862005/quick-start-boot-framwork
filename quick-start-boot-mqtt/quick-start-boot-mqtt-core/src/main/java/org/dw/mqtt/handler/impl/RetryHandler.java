package org.dw.mqtt.handler.impl;

import java.util.concurrent.TimeUnit;

import org.dw.mqtt.handler.MQTTContext;
import org.dw.mqtt.handler.MQTTHandler;
import org.dw.mqtt.message.MQTTMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 消息重试处理器
 * 用于处理消息处理失败时的重试逻辑
 */
public class RetryHandler implements MQTTHandler {
    
    private static final Logger log = LoggerFactory.getLogger(RetryHandler.class);
    
    private final int maxRetries;
    private final long retryDelayMillis;

    public RetryHandler(int maxRetries, long retryDelayMillis) {
        this.maxRetries = maxRetries;
        this.retryDelayMillis = retryDelayMillis;
    }

    @Override
    public void handle(MQTTMessage message, MQTTContext ctx) throws Exception {
        int retryCount = 0;
        Exception lastException = null;

        while (retryCount <= maxRetries) {
            try {
                // 继续处理
                ctx.fireNext(message);
                return; // 处理成功，退出
            } catch (Exception e) {
                lastException = e;
                retryCount++;
                
                if (retryCount <= maxRetries) {
                    log.warn("Message processing failed, retrying ({}/{})", 
                        retryCount, maxRetries, e);
                    TimeUnit.MILLISECONDS.sleep(retryDelayMillis);
                }
            }
        }

        // 所有重试都失败
        log.error("Message processing failed after {} retries", maxRetries, lastException);
        assert lastException != null;
        throw lastException;
    }

    @Override
    public String getName() {
        return "retry";
    }
} 