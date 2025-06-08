package org.dw.mqtt.handler.impl;

import org.dw.mqtt.handler.MQTTContext;
import org.dw.mqtt.handler.MQTTHandler;
import org.dw.mqtt.message.MQTTMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 消息验证处理器
 * 用于验证消息的合法性，如：消息格式、消息大小、消息类型等
 */
public class MessageValidatorHandler implements MQTTHandler {
    
    private static final Logger log = LoggerFactory.getLogger(MessageValidatorHandler.class);
    
    private final int maxPayloadSize;
    private final String[] allowedTopics;

    public MessageValidatorHandler(int maxPayloadSize, String[] allowedTopics) {
        this.maxPayloadSize = maxPayloadSize;
        this.allowedTopics = allowedTopics;
    }

    @Override
    public void handle(MQTTMessage message, MQTTContext ctx) throws Exception {
        // 验证消息大小
        if (message.getPayload().length > maxPayloadSize) {
            log.error("Message payload size exceeds limit: {} > {}", 
                message.getPayload().length, maxPayloadSize);
            return; // 中断处理链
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
            return; // 中断处理链
        }

        // 验证通过，继续处理
        ctx.fireNext(message);
    }

    @Override
    public String getName() {
        return "validator";
    }
} 