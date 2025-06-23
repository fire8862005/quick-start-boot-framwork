package org.dw.netty.sample.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import org.dw.netty.common.message.AbstractMessage;

import lombok.Getter;
import lombok.Setter;

/**
 * 示例消息类，演示Jackson多态类型处理
 * <p>
 * 通过@JsonTypeName注解明确指定了类型名称为"example"
 *
 * @author praying
 * @date 2024/07/15
 */
@JsonTypeName("example")
@Getter
@Setter
public class ExampleMessage extends AbstractMessage {
    
    /**
     * 消息内容
     */
    private String content;
    
    /**
     * 优先级
     */
    private int priority;
    
    /**
     * 默认构造函数
     */
    public ExampleMessage() {
        super();
    }
    
    /**
     * 构造函数
     * 
     * @param content 消息内容
     * @param priority 优先级
     */
    public ExampleMessage(String content, int priority) {
        super();
        this.content = content;
        this.priority = priority;
    }
    
    /**
     * 完整构造函数
     * 
     * @param id 消息ID
     * @param timestamp 时间戳
     * @param content 消息内容
     * @param priority 优先级
     */
    public ExampleMessage(String id, long timestamp, String content, int priority) {
        super(id, timestamp);
        this.content = content;
        this.priority = priority;
    }
} 