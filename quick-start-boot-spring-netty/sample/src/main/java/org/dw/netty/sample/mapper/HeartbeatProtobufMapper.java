package org.dw.netty.sample.mapper;

import org.dw.netty.core.message.MessageProto;
import org.dw.netty.core.protocol.support.AbstractProtobufMessageMapper;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.springframework.stereotype.Component;

@Component
public class HeartbeatProtobufMapper extends AbstractProtobufMessageMapper<MessageProto.Heartbeat, HeartbeatMessage> {

    @Override
    public HeartbeatMessage map(MessageProto.Heartbeat protobuf) {
        HeartbeatMessage message = new HeartbeatMessage(protobuf.getClientId(), protobuf.getVersion());
        if (!protobuf.getStatus().isBlank()) {
            message.setStatus(protobuf.getStatus());
            return message;
        }
        message.setStatus(protobuf.getAlive() ? "alive" : "dead");
        return message;
    }

    @Override
    public boolean match(MessageProto.Heartbeat message) {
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
