package org.dw.reliablemessage.api.listener;

import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * 可靠消息处理器。
 *
 * @param <T> 业务载荷类型
 */
@FunctionalInterface
public interface ReliableMessageHandler<T> {

    /**
     * 处理一条可靠消息。
     *
     * @param message 可靠消息
     * @throws Exception 处理异常
     */
    void handle(ReliableMessage<T> message) throws Exception;
}
