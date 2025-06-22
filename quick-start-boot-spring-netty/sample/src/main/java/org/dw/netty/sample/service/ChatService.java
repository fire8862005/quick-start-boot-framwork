package org.dw.netty.sample.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.api.NettyMessageService;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天服务
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ChatService
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {
    
    private final NettyMessageService nettyMessageService;
    private final UserService userService;
    
    // 在线用户缓存
    private final Map<String, Long> onlineUsers = new ConcurrentHashMap<>();
    
    /**
     * 检查用户是否在线
     */
    public boolean isUserOnline(String username) {
        return onlineUsers.containsKey(username);
    }
    
    /**
     * 发送私聊消息
     */
    public void sendPrivateMessage(ChatMessage message) {
        // 构建私聊消息
        ChatMessage privateMessage = new ChatMessage(
            message.getUsername(),
            message.getContent(),
            message.getTargetUser()
        );
        
        // 发送给目标用户
        nettyMessageService.sendMessage(message.getTargetUser(), privateMessage);
        
        // 发送给发送者（确认消息）
        ResponseMessage confirmMessage = ResponseMessage.success(
            Map.of(
                "type", "private_sent",
                "targetUser", message.getTargetUser(),
                "content", message.getContent(),
                "timestamp", System.currentTimeMillis()
            ),
            message.getMessageId()
        );
        nettyMessageService.sendMessage(message.getUsername(), confirmMessage);
        
        log.info("私聊消息已发送: {} -> {}", message.getUsername(), message.getTargetUser());
    }
    
    /**
     * 广播消息给所有在线用户
     */
    public void broadcastMessage(ChatMessage message) {
        // 构建广播消息
        ChatMessage broadcastMessage = new ChatMessage(
            message.getUsername(),
            message.getContent()
        );
        
        // 获取所有在线用户
        List<String> onlineUserList = getOnlineUsers();
        
        // 广播给所有在线用户（除了发送者）
        for (String username : onlineUserList) {
            if (!username.equals(message.getUsername())) {
                try {
                    nettyMessageService.sendMessage(username, broadcastMessage);
                } catch (Exception e) {
                    log.warn("发送广播消息给用户 {} 失败: {}", username, e.getMessage());
                }
            }
        }
        
        log.info("广播消息已发送给 {} 个用户", onlineUserList.size() - 1);
    }
    
    /**
     * 获取在线用户列表
     */
    public List<String> getOnlineUsers() {
        return List.copyOf(onlineUsers.keySet());
    }
    
    /**
     * 用户上线
     */
    public void userOnline(String username) {
        onlineUsers.put(username, System.currentTimeMillis());
        log.info("用户 {} 上线", username);
        
        // 通知其他用户有新用户上线
        notifyUserStatusChange(username, "online");
    }
    
    /**
     * 用户下线
     */
    public void userOffline(String username) {
        onlineUsers.remove(username);
        log.info("用户 {} 下线", username);
        
        // 通知其他用户有用户下线
        notifyUserStatusChange(username, "offline");
    }
    
    /**
     * 通知用户状态变化
     */
    private void notifyUserStatusChange(String username, String status) {
        ResponseMessage statusMessage = ResponseMessage.success(
            Map.of(
                "type", "user_status_change",
                "username", username,
                "status", status,
                "timestamp", System.currentTimeMillis()
            ),
            UUID.randomUUID().toString()
        );
        
        // 通知所有在线用户（除了状态变化的用户）
        for (String onlineUser : onlineUsers.keySet()) {
            if (!onlineUser.equals(username)) {
                try {
                    nettyMessageService.sendMessage(onlineUser, statusMessage);
                } catch (Exception e) {
                    log.warn("通知用户状态变化给 {} 失败: {}", onlineUser, e.getMessage());
                }
            }
        }
    }
    
    /**
     * 获取在线用户数量
     */
    public int getOnlineUserCount() {
        return onlineUsers.size();
    }
    
    /**
     * 清理超时用户
     */
    public void cleanupTimeoutUsers(long timeoutMs) {
        long currentTime = System.currentTimeMillis();
        onlineUsers.entrySet().removeIf(entry -> 
            (currentTime - entry.getValue()) > timeoutMs
        );
    }
} 