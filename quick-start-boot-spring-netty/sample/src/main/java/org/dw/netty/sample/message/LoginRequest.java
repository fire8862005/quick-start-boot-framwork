package org.dw.netty.sample.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import org.dw.netty.common.message.AbstractMessage;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录请求消息
 * <p>
 * 用于客户端向服务器发送登录请求。包含用户名和密码等认证信息。
 * 使用@JsonTypeName注解指定JSON序列化时的类型名称。
 *
 * @author praying
 * @date 2024/06/25
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonTypeName("login_request")
public class LoginRequest extends AbstractMessage {

    /**
     * 用户名
     */
    private String username;
    
    /**
     * 密码
     */
    private String password;
    
    /**
     * 客户端版本
     */
    private String clientVersion;
    
    /**
     * 登录类型（例如：密码、验证码、第三方等）
     */
    private String loginType;
    
    /**
     * 登录来源（例如：Web、App、小程序等）
     */
    private String source;
    
    /**
     * 构造一个带基本信息的登录请求
     *
     * @param username 用户名
     * @param password 密码
     */
    public LoginRequest(String username, String password) {
        super();
        this.username = username;
        this.password = password;
        this.loginType = "password";
        this.source = "sample";
    }

} 