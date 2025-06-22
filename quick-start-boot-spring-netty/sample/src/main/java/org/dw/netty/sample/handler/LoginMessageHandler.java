package org.dw.netty.sample.handler;

import java.util.Map;

import org.dw.netty.api.NettyMessageService;
import org.dw.netty.handler.AbstractMessageHandler;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.UserService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 登录消息处理器
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoginMessageHandler
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginMessageHandler extends AbstractMessageHandler<LoginMessage> {
    
    private final UserService userService;
    private final NettyMessageService nettyMessageService;
    
    @Override
    protected void doHandle(LoginMessage message) {
        log.info("处理登录消息: {}", message);
        
        try {
            // 验证登录信息
            if (message.getUsername() == null || message.getUsername().trim().isEmpty()) {
                log.warn("用户名不能为空");
                sendLoginFailureResponse(message, "用户名不能为空");
                return;
            }
            
            if (message.getPassword() == null || message.getPassword().trim().isEmpty()) {
                log.warn("密码不能为空");
                sendLoginFailureResponse(message, "密码不能为空");
                return;
            }
            
            // 执行登录逻辑
            boolean loginSuccess = userService.login(message.getUsername(), message.getPassword());
            
            if (loginSuccess) {
                log.info("用户 {} 登录成功", message.getUsername());
                
                // 注册用户连接信息
                userService.registerUserConnection(
                    message.getUsername(), 
                    message.getClientType(), 
                    message.getClientVersion(), 
                    message.getDeviceId()
                );
                
                sendLoginSuccessResponse(message);
            } else {
                log.warn("用户 {} 登录失败", message.getUsername());
                sendLoginFailureResponse(message, "用户名或密码错误");
            }
            
        } catch (Exception e) {
            log.error("处理登录消息失败", e);
            sendLoginFailureResponse(message, "登录处理失败: " + e.getMessage());
        }
    }
    
    /**
     * 发送登录成功响应
     */
    private void sendLoginSuccessResponse(LoginMessage message) {
        ResponseMessage response = ResponseMessage.success(
            Map.of(
                "messageId", message.getMessageId(),
                "timestamp", System.currentTimeMillis(),
                "username", message.getUsername(),
                "clientType", message.getClientType(),
                "sessionId", userService.generateSessionId(message.getUsername()),
                "onlineUsers", userService.getOnlineUsers()
            ),
            message.getMessageId()
        );
        
        // 通过用户名发送响应
        nettyMessageService.sendMessage(message.getUsername(), response);
    }
    
    /**
     * 发送登录失败响应
     */
    private void sendLoginFailureResponse(LoginMessage message, String errorMessage) {
        ResponseMessage response = ResponseMessage.error(401, errorMessage, message.getMessageId());
        nettyMessageService.sendMessage(message.getUsername(), response);
    }
} 