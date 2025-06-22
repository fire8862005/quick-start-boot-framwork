package org.dw.netty.message;

/**
 * 消息顶层接口，所有业务消息必须实现此接口
 * 
 * @author praying
 * @date 2024/3/18 22:30
 * @description Message
 */
public interface Message {
    
    /**
     * 获取消息类型标识
     * 
     * @return 消息类型标识
     */
    String getMessageType();
    
    /**
     * 获取消息ID，用于消息追踪
     * 
     * @return 消息ID
     */
    String getMessageId();
    
    /**
     * 获取消息时间戳
     * 
     * @return 消息时间戳
     */
    long getTimestamp();
} 