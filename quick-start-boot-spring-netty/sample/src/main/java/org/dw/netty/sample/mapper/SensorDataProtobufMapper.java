package org.dw.netty.sample.mapper;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.dw.netty.sample.message.SensorDataMessage;
import org.springframework.stereotype.Component;

/**
 * Sample 默认 Protobuf 传感器数据映射器。
 */
@Component
public class SensorDataProtobufMapper implements ProtocolMessageMapper<MessageProto.SensorData, SensorDataMessage> {

    @Override
    public String protocolName() {
        return ProtocolNames.PROTOBUF;
    }

    @Override
    public SensorDataMessage map(MessageProto.SensorData protobuf) {
        // 当前示例只抽取最核心的 value 字段，刻意保持 mapper 极简。
        return new SensorDataMessage(protobuf.getValue());
    }

    @Override
    public boolean supports(MessageProto.SensorData message) {
        return true;
    }

    @Override
    public String mapperKey() {
        return MessageProto.SensorData.getDescriptor().getName();
    }

    @Override
    public int getOrder() {
        return 20;
    }

}
