package org.dw.netty.sample.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 用户服务
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description UserService
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {
    
    // 用户认证信息（示例数据）
    private final Map<String, String> userCredentials = Map.of(
        "user1", "password123",
        "user2", "password456",
        "admin", "admin123"
    );
    
    // 用户会话信息
    private final Map<String, UserSession> userSessions = new ConcurrentHashMap<>();
    
    // 客户端状态信息
    private final Map<String, ClientInfo> clientInfos = new ConcurrentHashMap<>();
    
    /**
     * 用户登录
     */
    public boolean login(String username, String password) {
        boolean authenticated = authenticateUser(username, password);
        if (authenticated) {
            log.info("用户 {} 登录成功", username);
            // 这里可以添加登录成功后的处理逻辑
        } else {
            log.warn("用户 {} 登录失败", username);
        }
        return authenticated;
    }
    
    /**
     * 用户认证
     */
    public boolean authenticateUser(String username, String password) {
        String storedPassword = userCredentials.get(username);
        return storedPassword != null && storedPassword.equals(password);
    }
    
    /**
     * 注册用户连接
     */
    public void registerUserConnection(String username, String clientType, String clientVersion, String deviceId) {
        // 创建用户会话
        UserSession session = new UserSession();
        session.setUsername(username);
        session.setSessionId(generateSessionId(username));
        session.setClientType(clientType);
        session.setClientVersion(clientVersion);
        session.setDeviceId(deviceId);
        session.setLoginTime(System.currentTimeMillis());
        session.setLastActiveTime(System.currentTimeMillis());
        
        userSessions.put(username, session);
        
        log.info("用户 {} 连接已注册", username);
    }
    
    /**
     * 生成会话ID
     */
    public String generateSessionId(String username) {
        return username + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
    
    /**
     * 更新客户端状态
     */
    public void updateClientStatus(String clientId, String status) {
        ClientInfo clientInfo = clientInfos.computeIfAbsent(clientId, k -> new ClientInfo());
        clientInfo.setClientId(clientId);
        clientInfo.setStatus(status);
        clientInfo.setLastUpdateTime(System.currentTimeMillis());
    }
    
    /**
     * 更新客户端版本
     */
    public void updateClientVersion(String clientId, String version) {
        ClientInfo clientInfo = clientInfos.computeIfAbsent(clientId, k -> new ClientInfo());
        clientInfo.setClientId(clientId);
        clientInfo.setVersion(version);
        clientInfo.setLastUpdateTime(System.currentTimeMillis());
    }
    
    /**
     * 获取在线用户列表
     */
    public List<String> getOnlineUsers() {
        return List.copyOf(userSessions.keySet());
    }
    
    /**
     * 获取用户会话信息
     */
    public UserSession getUserSession(String username) {
        return userSessions.get(username);
    }
    
    /**
     * 获取客户端信息
     */
    public ClientInfo getClientInfo(String clientId) {
        return clientInfos.get(clientId);
    }
    
    /**
     * 用户下线
     */
    public void userLogout(String username) {
        userSessions.remove(username);
        log.info("用户 {} 已下线", username);
    }
    
    /**
     * 清理超时会话
     */
    public void cleanupTimeoutSessions(long timeoutMs) {
        long currentTime = System.currentTimeMillis();
        userSessions.entrySet().removeIf(entry -> 
            (currentTime - entry.getValue().getLastActiveTime()) > timeoutMs
        );
    }
    
    /**
     * 用户会话信息
     */
    public static class UserSession {
        private String username;
        private String sessionId;
        private String clientType;
        private String clientVersion;
        private String deviceId;
        private long loginTime;
        private long lastActiveTime;
        
        // getters and setters
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        
        public String getSessionId() { return sessionId; }
        public void setSessionId(String sessionId) { this.sessionId = sessionId; }
        
        public String getClientType() { return clientType; }
        public void setClientType(String clientType) { this.clientType = clientType; }
        
        public String getClientVersion() { return clientVersion; }
        public void setClientVersion(String clientVersion) { this.clientVersion = clientVersion; }
        
        public String getDeviceId() { return deviceId; }
        public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
        
        public long getLoginTime() { return loginTime; }
        public void setLoginTime(long loginTime) { this.loginTime = loginTime; }
        
        public long getLastActiveTime() { return lastActiveTime; }
        public void setLastActiveTime(long lastActiveTime) { this.lastActiveTime = lastActiveTime; }
    }
    
    /**
     * 客户端信息
     */
    public static class ClientInfo {
        private String clientId;
        private String status;
        private String version;
        private long lastUpdateTime;
        
        // getters and setters
        public String getClientId() { return clientId; }
        public void setClientId(String clientId) { this.clientId = clientId; }
        
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        
        public String getVersion() { return version; }
        public void setVersion(String version) { this.version = version; }
        
        public long getLastUpdateTime() { return lastUpdateTime; }
        public void setLastUpdateTime(long lastUpdateTime) { this.lastUpdateTime = lastUpdateTime; }
    }
} 