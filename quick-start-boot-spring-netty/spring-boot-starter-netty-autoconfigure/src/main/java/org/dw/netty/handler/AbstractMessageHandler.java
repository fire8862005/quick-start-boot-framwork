package org.dw.netty.handler;

import org.dw.netty.message.Message;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 消息处理器抽象基类，提供通用的消息处理逻辑
 * 
 * @author praying
 * @date 2024/3/18 22:35
 * @description AbstractMessageHandler
 * @param <T> 消息类型
 */
@Slf4j
public abstract class AbstractMessageHandler<T extends Message> implements MessageHandler<T> {

    @Override
    public Class<T> getMessageType() {
        return ClassUtil.getActualType(this, MessageHandler.class, "T");
    }

    @Override
    public void handle(T message) {
        try {
            log.debug("开始处理消息: {} - {}", message.getMessageType(), message.getMessageId());
            
            // 前置处理
            beforeHandle(message);
            
            // 核心业务处理
            doHandle(message);
            
            // 后置处理
            afterHandle(message);
            
            log.debug("消息处理完成: {} - {}", message.getMessageType(), message.getMessageId());
            
        } catch (BusinessException e) {
            // 业务异常：记录日志，调用错误处理钩子，但不重新抛出
            log.warn("业务处理异常: {} - {}: {}", 
                message.getMessageType(), message.getMessageId(), e.getMessage());
            onHandleError(message, e);
            // 业务异常不传播到 GlobalExceptionHandler
            
        } catch (Exception e) {
            // 系统异常：记录日志，调用错误处理钩子，然后重新抛出
            log.error("系统处理异常: {} - {}", message.getMessageType(), message.getMessageId(), e);
            onHandleError(message, e);
            // 系统异常需要传播到 GlobalExceptionHandler 进行统一处理
            throw e;
        }
    }
    
    /**
     * 消息处理前的钩子方法
     * 
     * @param message 消息
     */
    protected void beforeHandle(T message) {
        // 子类可以重写此方法
    }
    
    /**
     * 核心业务处理方法，子类必须实现
     * 
     * @param message 消息
     */
    protected abstract void doHandle(T message);
    
    /**
     * 消息处理后的钩子方法
     * 
     * @param message 消息
     */
    protected void afterHandle(T message) {
        // 子类可以重写此方法
    }
    
    /**
     * 消息处理异常时的钩子方法
     * 
     * @param message 消息
     * @param exception 异常
     */
    protected void onHandleError(T message, Exception exception) {
        // 子类可以重写此方法，实现自定义的错误处理逻辑
        // 例如：发送错误响应、记录业务日志、清理资源等
    }
    
    /**
     * 业务异常基类
     * 继承此异常类型的异常将被视为业务异常，不会传播到 GlobalExceptionHandler
     */
    public static class BusinessException extends RuntimeException {
        
        public BusinessException(String message) {
            super(message);
        }
        
        public BusinessException(String message, Throwable cause) {
            super(message, cause);
        }
        
        public BusinessException(Throwable cause) {
            super(cause);
        }
    }
} 