package org.dw.mqtt.handler;

import org.dw.mqtt.converter.DataConverter;
import org.dw.mqtt.message.MQTTMessage;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.support.ChainHandler;

/**
 * 消息转换处理器
 */
@Slf4j
@Component
public class MessageConverterHandler implements ChainHandler<MQTTMessage> {
    
    private final DataConverter dataConverter;

    public MessageConverterHandler(DataConverter dataConverter) {
        this.dataConverter = dataConverter;
    }

    @Override
    public boolean canHandled(MQTTMessage message) {
        return true;
    }

    @Override
    public void handler(MQTTMessage message) {
        log.info("Received message: topic={}, payload={}", message.getTopic(), message.getPayload());
        // Object convertedPayload = dataConverter.fromBytes(message.getPayload());
        // ctx.setAttribute("convertedPayload", convertedPayload);
    }

    @Override
    public String mark() {
        return "MQTTV3";
    }

    @Override
    public int getOrder() {
        return 400;
    }
} 