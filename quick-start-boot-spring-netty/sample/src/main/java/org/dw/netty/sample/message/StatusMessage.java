package org.dw.netty.sample.message;

import org.dw.netty.common.message.AbstractMessage;

import lombok.Getter;
import lombok.Setter;

/**
 * 状态消息类，演示不使用@JsonTypeName注解的情况
 * <p>
 * 由于没有使用@JsonTypeName注解，序列化时会使用类名的小写形式作为类型标识符，
 * 即"statusmessage"
 *
 * @author praying
 * @date 2024/07/15
 */
@Getter
@Setter
public class StatusMessage extends AbstractMessage {
    
    /**
     * 状态码
     */
    private String code;
    
    /**
     * 状态描述
     */
    private String description;
    
    /**
     * 是否成功
     */
    private boolean success;
    
    /**
     * 默认构造函数
     */
    public StatusMessage() {
        super();
    }
    
    /**
     * 构造函数
     * 
     * @param code 状态码
     * @param description 状态描述
     * @param success 是否成功
     */
    public StatusMessage(String code, String description, boolean success) {
        super();
        this.code = code;
        this.description = description;
        this.success = success;
    }
    
    /**
     * 完整构造函数
     * 
     * @param id 消息ID
     * @param timestamp 时间戳
     * @param code 状态码
     * @param description 状态描述
     * @param success 是否成功
     */
    public StatusMessage(String id, long timestamp, String code, String description, boolean success) {
        super(id, timestamp);
        this.code = code;
        this.description = description;
        this.success = success;
    }
} 