package org.dw.netty.api.processor;

import org.dw.netty.common.message.Message;

/**
 * 命令型消息处理器公开基类。
 * <p>
 * 适用于只处理、不自动回包的业务消息处理场景。
 */
public abstract class AbstractCommandProcessor<T extends Message>
        extends org.dw.netty.core.message.AbstractCommandProcessor<T> {
}
