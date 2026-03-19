package org.dw.reliablemessage.core.listener;

import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * 监听器调用器。
 */
public interface ListenerInvoker {

    /**
     * 调用业务监听器。
     *
     * @param message 消息对象
     * @throws Exception 业务异常
     */
    void invoke(ReliableMessage<?> message) throws Exception;
}
