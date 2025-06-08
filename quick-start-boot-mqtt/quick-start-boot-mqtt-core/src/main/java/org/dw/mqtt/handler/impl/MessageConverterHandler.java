package org.dw.mqtt.handler.impl;

import org.dw.mqtt.converter.DataConverter;
import org.dw.mqtt.handler.MQTTContext;
import org.dw.mqtt.handler.MQTTHandler;
import org.dw.mqtt.message.MQTTMessage;

/**
 * 消息转换处理器
 */
public class MessageConverterHandler implements MQTTHandler {
    
    private final DataConverter dataConverter;

    public MessageConverterHandler(DataConverter dataConverter) {
        this.dataConverter = dataConverter;
    }

    @Override
    public void handle(MQTTMessage message, MQTTContext ctx) throws Exception {
        // Object convertedPayload = dataConverter.fromBytes(message.getPayload());
        // ctx.setAttribute("convertedPayload", convertedPayload);
        ctx.fireNext(message);
    }

    @Override
    public String getName() {
        return "converter";
    }
} 