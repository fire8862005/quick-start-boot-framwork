package org.dw.reliablemessage.core.consumer;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.core.listener.RegisteredListener;

/**
 * 业务 listener 调用 seam。
 */
interface BusinessMessageInvoker {

    /**
     * 调用注册 listener。
     * @param registeredListener 已注册的消费 listener
     * @param message 已按 listener payload 类型反序列化的可靠消息
     */
    void invoke(RegisteredListener registeredListener, ReliableMessage<?> message);

}
