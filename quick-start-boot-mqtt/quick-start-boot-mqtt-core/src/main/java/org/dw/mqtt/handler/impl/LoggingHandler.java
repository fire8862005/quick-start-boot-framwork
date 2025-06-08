package org.dw.mqtt.handler.impl;

import org.dw.mqtt.handler.MQTTContext;
import org.dw.mqtt.handler.MQTTHandler;
import org.dw.mqtt.message.MQTTMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 日志处理器
 */
public class LoggingHandler implements MQTTHandler {
    
    private static final Logger log = LoggerFactory.getLogger(LoggingHandler.class);

    @Override
    public void handle(MQTTMessage message, MQTTContext ctx) throws Exception {
        log.info("Received message: topic={}, payload={}", message.getTopic(), message.getPayload());
        ctx.fireNext(message);
    }

    @Override
    public String getName() {
        return "logging";
    }
} 