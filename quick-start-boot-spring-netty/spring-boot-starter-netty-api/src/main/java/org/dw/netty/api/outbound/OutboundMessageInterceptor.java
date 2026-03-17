package org.dw.netty.api.outbound;

import org.dw.netty.common.message.Message;

/**
 * 出站消息拦截器公开 SPI。
 * <p>
 * 业务侧可以在消息真正写出到 Channel 之前，统一做审计、补头或改写。
 */
public interface OutboundMessageInterceptor<T extends Message>
        extends org.dw.netty.core.message.OutboundMessageInterceptor<T> {
}
