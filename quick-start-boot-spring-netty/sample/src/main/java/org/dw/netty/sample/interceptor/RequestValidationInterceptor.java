package org.dw.netty.sample.interceptor;

import org.dw.netty.api.outbound.OutboundMessageInterceptor;
import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.sample.message.LoginMessage;
import org.springframework.stereotype.Component;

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
    public boolean beforeSend(MessageContext context, LoginMessage message) {
        // 这里演示的是“出站前统一校验”，所以逻辑集中在 beforeSend，而不是散落到控制器或服务层。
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
    public void afterSend(MessageContext context, LoginMessage message, SendResult result) {
        if (result.successful()) {
            log.debug("登录消息发送成功: {}", message.getId());
            return;
        }
        // 失败场景在 sample 中只记录日志，不做自动重试，避免示例逻辑过重。
        log.warn("登录消息发送失败: {}", message.getId());
    }

}
