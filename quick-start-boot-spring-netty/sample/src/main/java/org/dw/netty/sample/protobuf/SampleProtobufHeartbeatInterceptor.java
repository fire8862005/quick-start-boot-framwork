package org.dw.netty.sample.protobuf;

import org.dw.netty.api.inbound.InboundMessageInterceptor;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import org.dw.netty.api.context.MessageContext;
import lombok.RequiredArgsConstructor;

/**
 * Sample protobuf 心跳入站记录钩子。
 * <p>
 * 通过公开入站 SPI 观察映射后的业务消息，避免 sample 测试依赖 core 内部分发实现。
 */
@Component
@Profile("protobuf")
@RequiredArgsConstructor
public class SampleProtobufHeartbeatInterceptor implements InboundMessageInterceptor<HeartbeatMessage> {

    private final SampleProtobufProtocolRecorder sampleProtobufProtocolRecorder;

    @Override
    public Class<HeartbeatMessage> getMessageType() {
        return HeartbeatMessage.class;
    }

    @Override
    public HeartbeatMessage intercept(MessageContext context, HeartbeatMessage message) {
        sampleProtobufProtocolRecorder.record(message);
        return message;
    }

}
