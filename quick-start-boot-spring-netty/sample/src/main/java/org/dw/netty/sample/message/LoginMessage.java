package org.dw.netty.sample.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import org.dw.netty.common.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 登录消息
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoginMessage
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("login")
public class LoginMessage extends AbstractMessage {
    
    /**
     * 用户名
     */
    private String username;
    
    /**
     * 密码
     */
    private String password;
    
    /**
     * 客户端类型
     */
    private String clientType = "web";
    
    /**
     * 客户端版本
     */
    private String clientVersion;
    
    /**
     * 设备ID
     */
    private String deviceId;


    public LoginMessage() {
        super();
    }
    
    public LoginMessage(String username, String password) {
        super();
        this.username = username;
        this.password = password;
    }
    
    public LoginMessage(String username, String password, String clientType) {
        super();
        this.username = username;
        this.password = password;
        this.clientType = clientType;
    }
} 