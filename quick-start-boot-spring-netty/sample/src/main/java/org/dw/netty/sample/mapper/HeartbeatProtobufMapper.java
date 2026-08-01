package org.dw.netty.sample.mapper;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.springframework.stereotype.Component;

/**
 * Sample 默认 Protobuf 心跳映射器。
 */
@Component
public class HeartbeatProtobufMapper implements ProtocolMessageMapper<MessageProto.Heartbeat, HeartbeatMessage> {

    @Override
    public String protocolName() {
        return ProtocolNames.PROTOBUF;
    }

    @Override
    public HeartbeatMessage map(MessageProto.Heartbeat protobuf) {
        HeartbeatMessage message = new HeartbeatMessage(protobuf.getClientId(), protobuf.getVersion());
        if (!protobuf.getStatus().isBlank()) {
            // 新协议优先使用明确 status 字段，兼容旧协议时再退回 alive 布尔语义。
            message.setStatus(protobuf.getStatus());
            return message;
        }
        message.setStatus(protobuf.getAlive() ? "alive" : "dead");
        return message;
    }

    @Override
    public boolean supports(MessageProto.Heartbeat message) {
        return true;
    }

    @Override
    public String mapperKey() {
        return MessageProto.Heartbeat.getDescriptor().getName();
    }

    @Override
    public int getOrder() {
        return 20;
    }

}
