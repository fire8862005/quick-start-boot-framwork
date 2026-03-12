package org.dw.netty.sample.service;

import java.util.Map;

import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.SampleSessionService.UserSession;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例登录应用服务。
 * <p>
 * 负责承接 Sample 登录消息对应的账号认证、会话登记和响应拼装逻辑，
 * 避免将这些业务规则继续放在 Netty 处理器中。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleLoginApplicationService {

    private final SampleAccountService sampleAccountService;
    private final SampleSessionService sampleSessionService;

    /**
     * 执行示例登录流程。
     */
    public ResponseMessage handleLogin(LoginMessage message, String connectionId) {
        log.info("处理示例登录: username={}, clientType={}", message.getUsername(), message.getClientType());

        if (!sampleAccountService.authenticate(message.getUsername(), message.getPassword())) {
            return ResponseMessage.error("401", "用户名或密码错误", message.getId());
        }
        if (!hasText(connectionId)) {
            log.warn("登录消息未获取到真实连接ID: username={}", message.getUsername());
            return ResponseMessage.error("500", "未获取到真实连接ID", message.getId());
        }

        try {
            UserSession session = sampleSessionService.registerLoginSession(
                    message.getUsername(),
                    connectionId,
                    message.getClientType(),
                    message.getClientVersion(),
                    message.getDeviceId());
            return ResponseMessage.success(buildSuccessData(message, session), message.getId());
        } catch (Exception e) {
            log.error("处理示例登录失败", e);
            return ResponseMessage.error("500", "登录失败: " + e.getMessage(), message.getId());
        }
    }

    private Map<String, Object> buildSuccessData(LoginMessage message, UserSession session) {
        return Map.of(
                "messageId", message.getId(),
                "timestamp", System.currentTimeMillis(),
                "username", message.getUsername(),
                "clientType", message.getClientType(),
                "sessionId", session.getSessionId(),
                "onlineUsers", sampleSessionService.getOnlineUsers());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
