package org.dw.reliablemessage.core.consumer;

import java.util.Map;

import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.core.listener.RegisteredListener;

/**
 * 默认业务 listener 调用器。
 */
final class DefaultBusinessMessageInvoker implements BusinessMessageInvoker {

    @Override
    public void invoke(RegisteredListener registeredListener, ReliableMessage<?> message) {
        if (registeredListener == null) {
            throw new ReliableMessageHandleException("未找到消费 listener",
                    new IllegalStateException("registeredListener must not be null"), false, Map.of("listenerId", ""));
        }
        try {
            registeredListener.invoker().invoke(message);
        }
        catch (Exception exception) {
            // 对外仍统一暴露框架消费异常，保持 orchestrator 原有失败策略入口不变。
            throw new ReliableMessageHandleException("处理消费消息失败", exception, false, Map.of("digest", message.getDigest(),
                    "topic", message.getTopic(), "listenerId", registeredListener.definition().getId()));
        }
    }

}
