package org.dw.netty.api.inbound;

import org.dw.netty.api.message.Message;
import org.springframework.core.Ordered;

import io.netty.channel.ChannelHandlerContext;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 全局入站消息统一预处理公开 SPI。
 *
 * @param <T> 当前钩子关注的消息类型
 */
public interface InboundMessageInterceptor<T extends Message> extends Ordered {

    @SuppressWarnings("unchecked")
    default Class<T> getMessageType() {
        return (Class<T>) (Class<?>) ClassUtil.getActualType(this, InboundMessageInterceptor.class, "T");
    }

    default boolean supports(ChannelHandlerContext ctx, T message) {
        return true;
    }

    /**
     * 执行统一入站预处理；返回值不能为 {@code null}。
     */
    T intercept(ChannelHandlerContext ctx, T message) throws Exception;

    default InboundInterceptorFailurePolicy failurePolicy() {
        return InboundInterceptorFailurePolicy.BLOCK;
    }

    @Override
    default int getOrder() {
        return 0;
    }

}
