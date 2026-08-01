package org.dw.netty.sample.binary;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.netty.sample.message.ExampleMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Sample binary 协议消息记录器。
 * <p>
 * 仅用于示例验证，记录 binary payload 经 mapper 转换后的统一业务消息。
 */
@Component
@Profile("binary")
public class SampleBinaryProtocolRecorder {

    private final CopyOnWriteArrayList<ExampleMessage> receivedMessages = new CopyOnWriteArrayList<>();

    public void record(ExampleMessage message) {
        if (message != null) {
            // binary 示例验证重点是“byte[] -> Message -> Processor”链路，因此记录最终业务消息即可。
            receivedMessages.add(message);
        }
    }

    public List<ExampleMessage> snapshot() {
        return List.copyOf(receivedMessages);
    }

    public void clear() {
        receivedMessages.clear();
    }

}
