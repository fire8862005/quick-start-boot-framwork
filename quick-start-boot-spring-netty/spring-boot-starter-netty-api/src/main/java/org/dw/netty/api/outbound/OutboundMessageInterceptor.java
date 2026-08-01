package org.dw.netty.api.outbound;

import org.dw.netty.api.message.Message;

import io.netty.channel.ChannelHandlerContext;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 出站消息拦截器公开 SPI。
 *
 * @param <T> 消息类型
 */
public interface OutboundMessageInterceptor<T extends Message> {

    boolean preProcess(ChannelHandlerContext ctx, T message);

    void postProcess(ChannelHandlerContext ctx, T message, boolean success);

    default Class<T> getMessageType() {
        return ClassUtil.getActualType(this, OutboundMessageInterceptor.class, "T");
    }

    default int getOrder() {
        return 0;
    }

}
