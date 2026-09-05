package org.dw.netty.sample.service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.api.message.BroadcastResult;
import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;
import org.dw.netty.sample.support.SampleConnectionAliasNamespaces;
import org.springframework.stereotype.Service;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例会话服务。
 * <p>
 * 负责维护 Sample 业务里的在线会话、业务别名绑定和下线清理逻辑， 同时统一承接按用户名 / clientId 的消息投递入口，避免示例层出现重复发送门面。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleSessionService {

    /**
     * 示例用户会话。
     */
    @Data
    public static class UserSession {

        private String username;

        private String sessionId;

        private String clientType;

        private String clientVersion;

        private String deviceId;

        private long loginTime;

        private long lastActiveTime;

        public UserSession(String username, String sessionId, String clientType, String clientVersion,
                String deviceId) {
            this.username = username;
            this.sessionId = sessionId;
            this.clientType = clientType;
            this.clientVersion = clientVersion;
            this.deviceId = deviceId;
            this.loginTime = System.currentTimeMillis();
            this.lastActiveTime = this.loginTime;
        }

        public void updateLastActiveTime() {
            this.lastActiveTime = System.currentTimeMillis();
        }

        public boolean isTimeout(long timeoutMs) {
            return System.currentTimeMillis() - lastActiveTime > timeoutMs;
        }

    }

    private final ConcurrentHashMap<String, UserSession> userSessions = new ConcurrentHashMap<>();

    private final NettyMessageService nettyMessageService;

    /**
     * 注册登录会话并刷新示例业务别名绑定。
     */
    public UserSession registerLoginSession(String username, String connectionId, String clientType,
            String clientVersion, String deviceId) {
        UserSession previousSession = getUserSession(username);
        UserSession session = registerUserConnection(username, clientType, clientVersion, deviceId);

        if (previousSession != null && hasText(previousSession.getSessionId())) {
            nettyMessageService.unbindConnectionAlias(SampleConnectionAliasNamespaces.SESSION_ID,
                    previousSession.getSessionId());
        }

        nettyMessageService.bindConnectionAlias(SampleConnectionAliasNamespaces.USERNAME, username, connectionId);
        nettyMessageService.bindConnectionAlias(SampleConnectionAliasNamespaces.SESSION_ID, session.getSessionId(),
                connectionId);

        log.info("示例登录会话已登记: username={}, sessionId={}, connectionId={}", username, session.getSessionId(),
                connectionId);
        return session;
    }

    /**
     * 注册测试接口使用的模拟会话。
     */
    public UserSession registerMockSession(String username, String clientType, String clientVersion, String deviceId) {
        UserSession session = registerUserConnection(username, clientType, clientVersion, deviceId);
        log.info("示例测试会话已登记: username={}, sessionId={}", username, session.getSessionId());
        return session;
    }

    /**
     * 判断指定示例用户是否在线。
     */
    public boolean isUserOnline(String username) {
        return hasText(username) && userSessions.containsKey(username);
    }

    /**
     * 获取当前在线用户数量。
     */
    public int getOnlineUserCount() {
        return userSessions.size();
    }

    /**
     * 获取当前在线用户列表快照。
     */
    public List<String> getOnlineUsers() {
        return List.copyOf(userSessions.keySet());
    }

    /**
     * 获取指定示例用户会话。
     */
    public UserSession getUserSession(String username) {
        return userSessions.get(username);
    }

    /**
     * 按用户名别名发送消息。
     */
    public CompletionStage<SendResult> sendMessageToUser(String username, Message message) {
        if (!isUserOnline(username) || message == null) {
            log.warn("按用户名发送消息失败: username={}, messageNull={}", username, message == null);
            return CompletableFuture.completedFuture(SendResult.failed(username, SendTargetType.ALIAS, SendRoute.NONE,
                    SendStatus.TARGET_NOT_FOUND, message == null ? "消息为空" : "用户不在线"));
        }
        return nettyMessageService.sendByAlias(SampleConnectionAliasNamespaces.USERNAME, username, message);
    }

    /**
     * 广播消息到当前所有连接。
     */
    public CompletionStage<BroadcastResult> broadcast(Message message) {
        if (message == null) {
            log.warn("广播消息失败: 消息为空");
            return CompletableFuture.failedFuture(new IllegalArgumentException("广播消息不能为空"));
        }
        return nettyMessageService.broadcast(message);
    }

    /**
     * 绑定 clientId 到真实连接。
     */
    public boolean bindClientConnection(String clientId, String connectionId) {
        if (!hasText(clientId) || !hasText(connectionId)) {
            return false;
        }
        boolean bound = nettyMessageService.bindConnectionAlias(SampleConnectionAliasNamespaces.CLIENT_ID, clientId,
                connectionId);
        if (bound) {
            log.debug("示例 clientId 已绑定: clientId={}, connectionId={}", clientId, connectionId);
        }
        return bound;
    }

    /**
     * 通过示例 clientId 发送消息。
     */
    public CompletionStage<SendResult> sendMessageToClient(String clientId, Message message) {
        if (!hasText(clientId) || message == null) {
            return CompletableFuture.completedFuture(SendResult.failed(clientId, SendTargetType.ALIAS, SendRoute.NONE,
                    SendStatus.TARGET_NOT_FOUND, message == null ? "消息为空" : "clientId 为空"));
        }
        return nettyMessageService.sendByAlias(SampleConnectionAliasNamespaces.CLIENT_ID, clientId, message);
    }

    /**
     * 获取当前活跃连接数。
     */
    public int getActiveConnectionCount() {
        return nettyMessageService.getActiveConnectionCount();
    }

    /**
     * 注销示例用户会话并清理业务别名。
     */
    public UserSession logout(String username) {
        if (!hasText(username)) {
            return null;
        }

        UserSession removedSession = userSessions.remove(username);
        nettyMessageService.unbindConnectionAlias(SampleConnectionAliasNamespaces.USERNAME, username);
        if (removedSession != null && hasText(removedSession.getSessionId())) {
            nettyMessageService.unbindConnectionAlias(SampleConnectionAliasNamespaces.SESSION_ID,
                    removedSession.getSessionId());
        }

        log.info("示例用户会话已注销: username={}", username);
        return removedSession;
    }

    private UserSession registerUserConnection(String username, String clientType, String clientVersion,
            String deviceId) {
        UserSession session = new UserSession(username, generateSessionId(username), clientType, clientVersion,
                deviceId);
        userSessions.put(username, session);
        log.info("用户 {} 连接已注册, sessionId={}", username, session.getSessionId());
        return session;
    }

    private String generateSessionId(String username) {
        return username + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

}
