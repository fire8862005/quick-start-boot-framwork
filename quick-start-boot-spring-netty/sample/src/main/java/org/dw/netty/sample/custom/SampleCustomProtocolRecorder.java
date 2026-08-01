package org.dw.netty.sample.custom;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.netty.sample.message.ExampleMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Sample 自定义协议消息记录器。
 * <p>
 * 仅用于示例验证，记录最近收到的自定义协议业务消息。
 */
@Component
@Profile("custom")
public class SampleCustomProtocolRecorder {

    private final CopyOnWriteArrayList<ExampleMessage> receivedMessages = new CopyOnWriteArrayList<>();

    public void record(ExampleMessage message) {
        if (message != null) {
            // 只保留内存记录，不做持久化，方便测试和示例观察。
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
