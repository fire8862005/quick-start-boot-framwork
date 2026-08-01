package org.dw.netty.sample.string;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.dw.netty.api.message.StringMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Sample string 协议消息记录器。
 * <p>
 * 仅用于示例验证，记录最近收到的文本消息，证明内置 string 协议可以直接进入统一分发链。
 */
@Component
@Profile("string")
public class SampleStringProtocolRecorder {

    private final CopyOnWriteArrayList<StringMessage> receivedMessages = new CopyOnWriteArrayList<>();

    public void record(StringMessage message) {
        if (message != null) {
            // string 示例只记录内存快照，不做业务持久化，便于冒烟测试和本地调试。
            receivedMessages.add(message);
        }
    }

    public List<StringMessage> snapshot() {
        return List.copyOf(receivedMessages);
    }

    public void clear() {
        receivedMessages.clear();
    }

}
