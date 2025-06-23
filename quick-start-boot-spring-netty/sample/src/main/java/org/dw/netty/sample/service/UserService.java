package org.dw.netty.sample.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import lombok.Data;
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
    
    /**
     * 用户会话类
     */
    @Data
    public static class UserSession {
        // 用户名
        private String username;
        // 会话ID
        private String sessionId;
        // 客户端类型（Web、App等）
        private String clientType;
        // 客户端版本
        private String clientVersion;
        // 设备ID
        private String deviceId;
        // 登录时间
        private long loginTime;
        // 最后活跃时间
        private long lastActiveTime;
        
        /**
         * 构造函数
         * 
         * @param username 用户名
         * @param sessionId 会话ID
         * @param clientType 客户端类型
         * @param clientVersion 客户端版本
         * @param deviceId 设备ID
         */
        public UserSession(String username, String sessionId, String clientType, 
                String clientVersion, String deviceId) {
            this.username = username;
            this.sessionId = sessionId;
            this.clientType = clientType;
            this.clientVersion = clientVersion;
            this.deviceId = deviceId;
            this.loginTime = System.currentTimeMillis();
            this.lastActiveTime = this.loginTime;
        }
        
        /**
         * 更新最后活跃时间
         */
        public void updateLastActiveTime() {
            this.lastActiveTime = System.currentTimeMillis();
        }
        
        /**
         * 判断会话是否超时
         * 
         * @param timeoutMs 超时时间（毫秒）
         * @return 是否超时
         */
        public boolean isTimeout(long timeoutMs) {
            return System.currentTimeMillis() - lastActiveTime > timeoutMs;
        }
    }
    
    // 用户会话映射
    private final ConcurrentHashMap<String, UserSession> userSessions = new ConcurrentHashMap<>();
    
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
        UserSession session = new UserSession(username, generateSessionId(username), clientType, clientVersion, deviceId);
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
        UserSession session = userSessions.remove(username);
        if (session != null) {
            log.info("用户 {} 已下线", username);
        }
    }
    
    /**
     * 更新用户活跃时间
     * 
     * @param username 用户名
     */
    public void updateUserActivity(String username) {
        UserSession session = userSessions.get(username);
        if (session != null) {
            session.updateLastActiveTime();
        }
    }
    
    /**
     * 判断用户是否已登录
     * 
     * @param username 用户名
     * @return 是否已登录
     */
    public boolean isUserLoggedIn(String username) {
        return userSessions.containsKey(username);
    }
    
    /**
     * 获取在线用户数量
     * 
     * @return 在线用户数量
     */
    public int getOnlineUserCount() {
        return userSessions.size();
    }
    
    /**
     * 清理超时会话
     * 
     * @param timeoutMs 超时时间（毫秒）
     * @return 清理的会话数量
     */
    public int cleanupTimeoutSessions(long timeoutMs) {
        int count = 0;
        for (Map.Entry<String, UserSession> entry : userSessions.entrySet()) {
            if (entry.getValue().isTimeout(timeoutMs)) {
                userSessions.remove(entry.getKey());
                log.info("清理超时会话: {}", entry.getKey());
                count++;
            }
        }
        return count;
    }
    
    /**
     * 获取用户会话统计信息
     * 
     * @return 统计信息
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new ConcurrentHashMap<>();
        stats.put("onlineUserCount", getOnlineUserCount());
        stats.put("userSessions", userSessions.keySet());
        
        // 按客户端类型统计
        Map<String, Long> clientTypeStats = userSessions.values().stream()
                .collect(Collectors.groupingBy(UserSession::getClientType, Collectors.counting()));
        stats.put("clientTypeStats", clientTypeStats);
        
        return stats;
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