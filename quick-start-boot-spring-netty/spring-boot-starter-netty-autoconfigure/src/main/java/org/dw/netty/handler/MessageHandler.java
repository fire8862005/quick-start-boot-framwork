package org.dw.netty.handler;

import org.dw.netty.message.Message;

/**
 * 消息处理器顶层接口，所有自定义消息处理器必须实现此接口
 * 
 * @author praying
 * @date 2024/3/18 22:32
 * @description MessageHandler
 * @param <T> 消息类型
 */
public interface MessageHandler<T extends Message> {
    
    /**
     * 处理消息
     * 
     * @param message 待处理的消息
     */
    void handle(T message);
    
    /**
     * 获取此处理器支持的消息类型
     * 
     * @return 消息类型
     */
    Class<T> getMessageType();
    
    /**
     * 获取处理器名称
     * 
     * @return 处理器名称
     */
    default String getHandlerName() {
        return this.getClass().getSimpleName();
    }
} 