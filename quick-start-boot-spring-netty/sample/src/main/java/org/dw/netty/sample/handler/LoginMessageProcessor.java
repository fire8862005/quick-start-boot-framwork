package org.dw.netty.sample.handler;

import java.util.Map;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.core.message.AbstractRequestProcessor;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.UserService;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 登录消息处理器
 * <p>
 * 负责处理客户端登录请求并返回登录结果响应
 * 
 * @author praying
 * @date 2024/3/18 23:45
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginMessageProcessor extends AbstractRequestProcessor<LoginMessage, ResponseMessage> {
    
    private final NettyMessageService nettyMessageService;
    private final UserService userService;

    
    @Override
    protected ResponseMessage doProcessRequest(ChannelHandlerContext ctx, LoginMessage message) {
        log.info("处理登录消息: {}", message);
        
        // 校验登录信息
        if (message.getUsername() == null || message.getUsername().trim().isEmpty()) {
            log.warn("用户名不能为空");
            throw new BusinessException("AUTH_ERROR", "用户名不能为空");
        }
        
        if (message.getPassword() == null || message.getPassword().trim().isEmpty()) {
            log.warn("密码不能为空");
            throw new BusinessException("AUTH_ERROR", "密码不能为空");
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
            
            // 关键步骤：将用户名注册为连接标识符
            // 这样后续就可以通过用户名发送消息到指定的连接
            nettyMessageService.registerConnection(message.getUsername(),ctx.channel());
            log.info("用户 {} 与连接 {} 建立映射关系", message.getUsername(), ctx.channel().id().asShortText());
            
            return createLoginSuccessResponse(message);
        } else {
            log.warn("用户 {} 登录失败", message.getUsername());
            throw new BusinessException("AUTH_FAILED", "用户名或密码错误");
        }
    }
    
    /**
     * 创建登录成功响应
     */
    private ResponseMessage createLoginSuccessResponse(LoginMessage message) {
        return ResponseMessage.success(
            Map.of(
                "messageId", message.getId(),
                "timestamp", System.currentTimeMillis(),
                "username", message.getUsername(),
                "clientType", message.getClientType(),
                "sessionId", userService.generateSessionId(message.getUsername()),
                "onlineUsers", userService.getOnlineUsers()
            ),
            message.getId()
        );
    }
} 