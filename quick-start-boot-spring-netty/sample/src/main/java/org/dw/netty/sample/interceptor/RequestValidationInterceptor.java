package org.dw.netty.sample.interceptor;

import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.dw.netty.sample.message.LoginRequest;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 登录请求验证拦截器
 * <p>
 * 这个拦截器专门处理LoginRequest类型的消息，在消息发送前验证用户名和密码
 * 是否符合基本格式要求。如果验证失败，则阻止消息发送。
 * <p>
 * 这是一个更具体的拦截器示例，展示了如何针对特定消息类型进行处理。
 *
 * @author praying
 * @date 2024/06/25
 */
@Slf4j
@Component
public class RequestValidationInterceptor implements OutboundMessageInterceptor<LoginRequest> {

    @Override
    public Class<LoginRequest> getMessageType() {
        return LoginRequest.class;
    }

    @Override
    public boolean preProcess(ChannelHandlerContext ctx, LoginRequest message) {
        log.debug("验证登录请求: {}", message.getId());
        
        // 验证用户名
        if (message.getUsername() == null || message.getUsername().isEmpty()) {
            log.warn("登录请求被拦截: 用户名不能为空, messageId={}", message.getId());
            return false;
        }
        
        // 验证密码
        if (message.getPassword() == null || message.getPassword().isEmpty()) {
            log.warn("登录请求被拦截: 密码不能为空, messageId={}", message.getId());
            return false;
        }
        
        // 验证密码长度
        if (message.getPassword().length() < 6) {
            log.warn("登录请求被拦截: 密码长度不足, messageId={}", message.getId());
            return false;
        }
        
        log.debug("登录请求验证通过: {}", message.getId());
        return true;
    }

    @Override
    public void postProcess(ChannelHandlerContext ctx, LoginRequest message, boolean success) {
        if (success) {
            log.debug("登录请求发送成功: {}", message.getId());
        } else {
            log.warn("登录请求发送失败: {}", message.getId());
        }
    }

} 