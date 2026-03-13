package org.dw.netty.api.processor;

import org.dw.netty.common.message.Message;

/**
 * 请求/响应型消息处理器公开基类。
 * <p>
 * 适用于处理后自动返回响应消息的业务场景。
 */
public abstract class AbstractRequestProcessor<T extends Message, R extends Message>
        extends org.dw.netty.core.message.AbstractRequestProcessor<T, R> {
}
