package org.dw.netty.api.processor;

import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.message.Message;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 命令型消息处理器公开基类。
 * <p>
 * 统一维护当前消息上下文属性，异常交给框架全局异常处理器处理。
 */
@Slf4j
public abstract class AbstractCommandProcessor<T extends Message> implements CommandProcessor<T> {

    @Override
    public Class<T> getMessageType() {
        return ClassUtil.getActualType(this, AbstractCommandProcessor.class, "T");
    }

    @Override
    public void processCommand(MessageContext context, T message) {
        log.debug("开始处理消息: {} - {}", message.getMessageType().getSimpleName(), message.getId());
        beforeHandle(context, message);
        doHandle(context, message);
        afterHandle(context, message);
        log.debug("消息处理完成: {} - {}", message.getMessageType().getSimpleName(), message.getId());
    }

    protected void beforeHandle(MessageContext context, T message) {
    }

    protected abstract void doHandle(MessageContext context, T message);

    protected void afterHandle(MessageContext context, T message) {
    }

}
