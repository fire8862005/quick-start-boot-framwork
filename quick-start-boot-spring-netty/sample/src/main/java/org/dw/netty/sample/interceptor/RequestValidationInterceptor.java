package org.dw.netty.sample.interceptor;

import org.dw.netty.core.message.OutboundMessageInterceptor;
import org.dw.netty.sample.message.LoginMessage;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 登录消息验证拦截器。
 * <p>
 * 统一针对 `LoginMessage` 做出站前校验，避免示例中同时维护两套登录模型。
 */
@Slf4j
@Component
public class RequestValidationInterceptor implements OutboundMessageInterceptor<LoginMessage> {

    @Override
    public Class<LoginMessage> getMessageType() {
        return LoginMessage.class;
    }

    @Override
    public boolean preProcess(ChannelHandlerContext ctx, LoginMessage message) {
        log.debug("验证登录消息: {}", message.getId());

        if (message.getUsername() == null || message.getUsername().isEmpty()) {
            log.warn("登录消息被拦截: 用户名不能为空, messageId={}", message.getId());
            return false;
        }
        if (message.getPassword() == null || message.getPassword().isEmpty()) {
            log.warn("登录消息被拦截: 密码不能为空, messageId={}", message.getId());
            return false;
        }
        if (message.getPassword().length() < 3) {
            log.warn("登录消息被拦截: 密码长度不足, messageId={}", message.getId());
            return false;
        }

        log.debug("登录消息验证通过: {}", message.getId());
        return true;
    }

    @Override
    public void postProcess(ChannelHandlerContext ctx, LoginMessage message, boolean success) {
        if (success) {
            log.debug("登录消息发送成功: {}", message.getId());
            return;
        }
        log.warn("登录消息发送失败: {}", message.getId());
    }
}
