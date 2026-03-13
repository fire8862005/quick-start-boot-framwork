package org.dw.netty.api.inbound;

import org.dw.netty.common.message.Message;
import org.springframework.core.Ordered;

import io.netty.channel.ChannelHandlerContext;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 全局入站消息统一预处理公开 SPI。
 * <p>
 * 在统一 {@link Message} 已形成、但尚未进入按类型分发前执行。
 * 适用于统一入库、审计、第三方通知、风控、幂等等跨消息类型场景。
 *
 * @param <T> 当前钩子关注的消息类型
 */
public interface InboundMessageInterceptor<T extends Message> extends Ordered {

    /**
     * 获取当前钩子关注的消息类型。
     * <p>
     * 返回 {@link Message}.class 时表示对所有统一业务消息生效。
     */
    @SuppressWarnings("unchecked")
    default Class<T> getMessageType() {
        return (Class<T>) (Class<?>) ClassUtil.getActualType(this, InboundMessageInterceptor.class, "T");
    }

    /**
     * 判断当前消息是否需要执行该钩子。
     */
    default boolean supports(ChannelHandlerContext ctx, T message) {
        return true;
    }

    /**
     * 执行统一入站预处理。
     * <p>
     * 可返回原消息，也可返回替换后的消息；返回值不能为 {@code null}。
     */
    T intercept(ChannelHandlerContext ctx, T message) throws Exception;

    /**
     * 当前钩子失败后的处理策略。
     */
    default InboundInterceptorFailurePolicy failurePolicy() {
        return InboundInterceptorFailurePolicy.BLOCK;
    }

    /**
     * 钩子执行顺序；值越小越先执行。
     */
    @Override
    default int getOrder() {
        return 0;
    }
}
