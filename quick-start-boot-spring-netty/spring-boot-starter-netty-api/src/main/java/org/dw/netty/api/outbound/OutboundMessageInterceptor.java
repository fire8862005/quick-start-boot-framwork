package org.dw.netty.api.outbound;

import org.dw.netty.common.message.Message;

/**
 * 出站消息拦截器公开 SPI。
 */
public interface OutboundMessageInterceptor<T extends Message>
        extends org.dw.netty.core.message.OutboundMessageInterceptor<T> {
}
