package org.dw.mqtt.handler;

import org.dw.mqtt.message.MQTTMessage;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.ChainHandler;

/**
 * 消息验证处理器
 * 用于验证消息的合法性，如：消息格式、消息大小、消息类型等
 */
@Slf4j
@Component
public class MessageValidatorHandler implements ChainHandler<MQTTMessage> {

    private final int maxPayloadSize;
    private final String[] allowedTopics;

    public MessageValidatorHandler(int maxPayloadSize, String[] allowedTopics) {
        this.maxPayloadSize = maxPayloadSize;
        this.allowedTopics = allowedTopics;
    }

    @Override
    public boolean canHandled(MQTTMessage message) {
        // 验证消息大小
        if (message.getPayload().length > maxPayloadSize) {
            log.error("Message payload size exceeds limit: {} > {}",
                    message.getPayload().length, maxPayloadSize);
            // 中断处理链
            return false;
        }

        // 验证主题
        boolean topicAllowed = false;
        for (String allowedTopic : allowedTopics) {
            if (message.getTopic().matches(allowedTopic)) {
                topicAllowed = true;
                break;
            }
        }

        if (!topicAllowed) {
            log.error("Message topic not allowed: {}", message.getTopic());
            // 中断处理链
            return false;
        }

        return true;
    }

    @Override
    public void handler(MQTTMessage message) {

    }

    @Override
    public String mark() {
        return "MQTTV3";
    }

    @Override
    public int getOrder() {
        return 200;
    }
} 