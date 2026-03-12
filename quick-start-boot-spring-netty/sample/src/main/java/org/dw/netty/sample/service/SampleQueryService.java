package org.dw.netty.sample.service;

import java.util.Map;

import org.dw.netty.sample.service.SampleSessionService.UserSession;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * 示例查询服务。
 * <p>
 * 负责 Sample HTTP 查询接口所需的状态聚合与响应视图组装，
 * 不承接任何会修改业务状态的命令型操作。
 */
@Service
@RequiredArgsConstructor
public class SampleQueryService {

    private final SampleSessionService sampleSessionService;

    /**
     * 获取健康摘要。
     */
    public Map<String, Object> getHealthSummary() {
        return Map.of(
                "status", "UP",
                "timestamp", System.currentTimeMillis(),
                "connections", sampleSessionService.getActiveConnectionCount(),
                "onlineUsers", sampleSessionService.getOnlineUserCount());
    }

    /**
     * 获取连接摘要。
     */
    public Map<String, Object> getConnectionSummary() {
        return Map.of(
                "activeConnections", sampleSessionService.getActiveConnectionCount(),
                "onlineUsers", sampleSessionService.getOnlineUsers(),
                "onlineUserCount", sampleSessionService.getOnlineUserCount(),
                "timestamp", System.currentTimeMillis());
    }

    /**
     * 获取示例用户信息。
     */
    public Map<String, Object> getUserInfo(String username) {
        UserSession session = sampleSessionService.getUserSession(username);
        if (session == null) {
            return null;
        }
        return Map.of(
                "username", session.getUsername(),
                "sessionId", session.getSessionId(),
                "clientType", session.getClientType(),
                "clientVersion", session.getClientVersion(),
                "deviceId", session.getDeviceId(),
                "loginTime", session.getLoginTime(),
                "lastActiveTime", session.getLastActiveTime(),
                "online", true);
    }

    /**
     * 获取测试接口响应。
     */
    public Map<String, Object> getTestSummary() {
        return Map.of(
                "message", "Sample 示例服务运行正常",
                "timestamp", System.currentTimeMillis(),
                "version", "1.0.0");
    }
}
