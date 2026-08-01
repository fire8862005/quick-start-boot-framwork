package org.dw.netty.sample.protobuf;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.netty.sample.message.HeartbeatMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Sample protobuf 协议消息记录器。
 * <p>
 * 仅用于示例验证，记录 protobuf envelope 映射成统一业务消息后的结果。
 */
@Component
@Profile("protobuf")
public class SampleProtobufProtocolRecorder {

    private final CopyOnWriteArrayList<HeartbeatMessage> receivedMessages = new CopyOnWriteArrayList<>();

    public void record(HeartbeatMessage message) {
        if (message != null) {
            // protobuf 示例验证重点是“PB 帧 -> MessageEnvelope -> Message”的完整入站链路。
            receivedMessages.add(message);
        }
    }

    public List<HeartbeatMessage> snapshot() {
        return List.copyOf(receivedMessages);
    }

    public void clear() {
        receivedMessages.clear();
    }

}
