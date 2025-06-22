package org.dw.netty.message;

import java.util.UUID;

import lombok.Data;

/**
 * 消息抽象基类，提供Message接口的默认实现
 * 
 * @author praying
 * @date 2024/3/18 22:50
 * @description AbstractMessage
 */
@Data
public abstract class AbstractMessage implements Message {
    
    /**
     * 消息ID
     */
    private String messageId;
    
    /**
     * 消息时间戳
     */
    private long timestamp;
    
    /**
     * 构造函数，自动生成消息ID和时间戳
     */
    protected AbstractMessage() {
        this.messageId = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
    }
    
    /**
     * 构造函数，使用指定的消息ID和时间戳
     * 
     * @param messageId 消息ID
     * @param timestamp 时间戳
     */
    protected AbstractMessage(String messageId, long timestamp) {
        this.messageId = messageId;
        this.timestamp = timestamp;
    }
    
    @Override
    public String getMessageId() {
        return messageId;
    }
    
    @Override
    public long getTimestamp() {
        return timestamp;
    }
    
    @Override
    public String getMessageType() {
        return this.getClass().getSimpleName();
    }
} 