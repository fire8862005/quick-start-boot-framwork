package org.dw.netty.api.processor;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.context.MessageContext;

/**
 * 消息处理器公开接口。
 *
 * @param <T> 此处理器能处理的消息类型
 */
public interface MessageProcessor<T extends Message> {

    /**
     * 处理指定消息。
     */
    void handle(MessageContext context, T message);

    /**
     * 返回该处理器关注的消息类型。
     */
    Class<T> getMessageType();

}
