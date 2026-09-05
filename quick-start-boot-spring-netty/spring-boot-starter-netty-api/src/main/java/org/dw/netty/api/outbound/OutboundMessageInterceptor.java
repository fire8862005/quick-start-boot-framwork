package org.dw.netty.api.outbound;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.context.MessageContext;

import quick.start.boot.core.utils.ClassUtil;

/**
 * 出站消息拦截器公开 SPI。
 *
 * @param <T> 消息类型
 */
public interface OutboundMessageInterceptor<T extends Message> {

    boolean beforeSend(MessageContext context, T message);

    void afterSend(MessageContext context, T message, SendResult result);

    default Class<T> getMessageType() {
        return ClassUtil.getActualType(this, OutboundMessageInterceptor.class, "T");
    }

    default int getOrder() {
        return 0;
    }

}
