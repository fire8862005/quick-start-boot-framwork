package org.dw.netty.sample.message;

import org.dw.netty.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 响应消息
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ResponseMessage
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ResponseMessage extends AbstractMessage {
    
    /**
     * 响应状态码
     */
    private int code = 200;
    
    /**
     * 响应消息
     */
    private String message = "success";
    
    /**
     * 响应数据
     */
    private Object data;
    
    /**
     * 原始消息ID（用于关联请求）
     */
    private String originalMessageId;
    
    public ResponseMessage() {
        super();
    }
    
    public ResponseMessage(int code, String message) {
        super();
        this.code = code;
        this.message = message;
    }
    
    public ResponseMessage(int code, String message, Object data) {
        super();
        this.code = code;
        this.message = message;
        this.data = data;
    }
    
    public ResponseMessage(int code, String message, Object data, String originalMessageId) {
        super();
        this.code = code;
        this.message = message;
        this.data = data;
        this.originalMessageId = originalMessageId;
    }
    
    /**
     * 创建成功响应
     */
    public static ResponseMessage success() {
        return new ResponseMessage(200, "success");
    }
    
    /**
     * 创建成功响应
     */
    public static ResponseMessage success(Object data) {
        return new ResponseMessage(200, "success", data);
    }
    
    /**
     * 创建成功响应
     */
    public static ResponseMessage success(Object data, String originalMessageId) {
        return new ResponseMessage(200, "success", data, originalMessageId);
    }
    
    /**
     * 创建失败响应
     */
    public static ResponseMessage error(int code, String message) {
        return new ResponseMessage(code, message);
    }
    
    /**
     * 创建失败响应
     */
    public static ResponseMessage error(int code, String message, String originalMessageId) {
        return new ResponseMessage(code, message, null, originalMessageId);
    }
} 