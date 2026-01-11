package org.dw.netty.sample.mapper;

import org.dw.netty.core.message.MessageProto;
import org.dw.netty.core.protocol.support.AbstractProtobufMessageMapper;
import org.dw.netty.sample.message.SensorDataMessage;
import org.springframework.stereotype.Component;

@Component
public class SensorDataProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.SensorData, SensorDataMessage> {

    @Override
    public SensorDataMessage map(MessageProto.SensorData protobuf) {
        return new SensorDataMessage(protobuf.getValue());
    }

    @Override
    public boolean match(MessageProto.SensorData message) {
        return true;
    }

    @Override
    public String mark() {
        return this.inBoundMessageType.getSimpleName();
    }

    @Override
    public int getOrder() {
        return 20;
    }
}