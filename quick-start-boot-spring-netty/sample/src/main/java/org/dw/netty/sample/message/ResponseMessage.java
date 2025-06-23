package org.dw.netty.sample.message;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonTypeName;

import org.dw.netty.common.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 响应消息
 * <p>
 * 用于服务端向客户端发送操作结果、状态通知等信息。
 *
 * @author praying
 * @date 2024/06/26
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("response")
public class ResponseMessage extends AbstractMessage {
    
    /**
     * 是否成功
     */
    private boolean success;
    
    /**
     * 消息代码
     */
    private String code;
    
    /**
     * 消息内容
     */
    private String message;
    
    /**
     * 关联的请求消息ID
     */
    private String requestId;
    
    /**
     * 额外数据
     */
    private Map<String, Object> data;
    
    /**
     * 默认构造函数，必须保留以支持Jackson反序列化
     */
    public ResponseMessage() {
        super();
    }
    
    /**
     * 完整构造函数
     * 
     * @param success 是否成功
     * @param code 消息代码
     * @param message 消息内容
     * @param requestId 关联的请求ID
     * @param data 额外数据
     */
    public ResponseMessage(boolean success, String code, String message, String requestId, Map<String, Object> data) {
        super();
        this.success = success;
        this.code = code;
        this.message = message;
        this.requestId = requestId;
        this.data = data;
    }
    
    /**
     * 创建成功响应
     * 
     * @param data 响应数据
     * @return 响应消息
     */
    public static ResponseMessage success(Map<String, Object> data) {
        return new ResponseMessage(
            true,
            "0",
            "Success",
            null,
            data
        );
    }
    
    /**
     * 创建成功响应（带关联请求ID）
     * 
     * @param data 响应数据
     * @param requestId 关联的请求ID
     * @return 响应消息
     */
    public static ResponseMessage success(Map<String, Object> data, String requestId) {
        return new ResponseMessage(
            true,
            "0",
            "Success",
            requestId,
            data
        );
    }
    
    /**
     * 创建错误响应
     * 
     * @param code 错误代码
     * @param message 错误消息
     * @return 响应消息
     */
    public static ResponseMessage error(String code, String message) {
        return new ResponseMessage(
            false,
            code,
            message,
            null,
            null
        );
    }
    
    /**
     * 创建错误响应（带关联请求ID）
     * 
     * @param code 错误代码
     * @param message 错误消息
     * @param requestId 关联的请求ID
     * @return 响应消息
     */
    public static ResponseMessage error(String code, String message, String requestId) {
        return new ResponseMessage(
            false,
            code,
            message,
            requestId,
            null
        );
    }
} 