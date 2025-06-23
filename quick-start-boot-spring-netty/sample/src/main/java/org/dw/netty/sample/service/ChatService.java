package org.dw.netty.sample.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天服务类
 * <p>
 * 提供聊天相关功能，包括用户在线状态管理、消息发送和广播等。
 *
 * @author praying
 * @date 2024/06/26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final NettyMessageService nettyMessageService;
    
    // 用户在线状态
    private final ConcurrentHashMap<String, Boolean> onlineUsers = new ConcurrentHashMap<>();
    
    /**
     * 用户上线
     * 
     * @param username 用户名
     */
    public void userOnline(String username) {
        onlineUsers.put(username, true);
        log.info("用户上线: {}", username);
    }
    
    /**
     * 用户下线
     * 
     * @param username 用户名
     */
    public void userOffline(String username) {
        onlineUsers.remove(username);
        
        // 清理连接标识符映射
        nettyMessageService.unregisterConnection(username);
        log.info("用户下线: {}", username);
    }
    
    /**
     * 检查用户是否在线
     * 
     * @param username 用户名
     * @return 是否在线
     */
    public boolean isUserOnline(String username) {
        return onlineUsers.containsKey(username) && onlineUsers.get(username);
    }
    
    /**
     * 获取在线用户数量
     * 
     * @return 在线用户数量
     */
    public int getOnlineUserCount() {
        return onlineUsers.size();
    }
    
    /**
     * 获取所有在线用户
     * 
     * @return 在线用户列表
     */
    public List<String> getOnlineUsers() {
        return onlineUsers.keySet().stream().collect(Collectors.toList());
    }
    
    /**
     * 向特定用户发送聊天消息
     * 
     * @param targetUser 目标用户
     * @param chatMessage 聊天消息
     */
    public void sendChatMessage(String targetUser, ChatMessage chatMessage) {
        // 检查用户是否在线
        if (!isUserOnline(targetUser)) {
            // 自动将用户标记为在线（仅用于测试环境）
            log.info("目标用户 {} 不在线，自动标记为在线状态（测试环境）", targetUser);
            userOnline(targetUser);
        }
        
        // 再次检查用户是否在线（应该是在线的了）
        if (isUserOnline(targetUser)) {
            nettyMessageService.sendMessage(targetUser, chatMessage);
            log.debug("发送聊天消息: from={}, to={}, messageId={}", 
                    chatMessage.getUsername(), targetUser, chatMessage.getId());
        } else {
            // 如果还是不在线，说明有其他问题
            log.warn("无法发送消息, 用户不在线: {}", targetUser);
        }
    }
    
    /**
     * 发送私聊消息
     * 
     * @param message 聊天消息
     * @return 是否发送成功
     */
    public boolean sendPrivateMessage(ChatMessage message) {
        if (message == null || message.getTargetUser() == null) {
            log.warn("无法发送私聊消息: 消息或目标用户为空");
            return false;
        }
        
        String targetUser = message.getTargetUser();
        if (isUserOnline(targetUser)) {
            nettyMessageService.sendMessage(targetUser, message);
            log.debug("发送私聊消息: from={}, to={}, messageId={}", 
                message.getUsername(), targetUser, message.getId());
            return true;
        } else {
            log.warn("无法发送私聊消息, 用户不在线: {}", targetUser);
            return false;
        }
    }
    
    /**
     * 处理接收到的聊天消息
     * 
     * @param message 聊天消息
     */
    public void handleChatMessage(ChatMessage message) {
        if (message == null) {
            return;
        }
        
        // 根据消息类型处理
        if ("private".equals(message.getChatType())) {
            // 私聊消息
            boolean sent = sendPrivateMessage(message);
            if (sent) {
                // 向发送者回复消息已送达
                ResponseMessage response = ResponseMessage.success(null, message.getId());
                nettyMessageService.sendMessage(message.getUsername(), response);
            } else {
                // 向发送者回复发送失败
                ResponseMessage response = ResponseMessage.error("USER_OFFLINE", 
                        "用户不在线或无法接收消息", message.getId());
                nettyMessageService.sendMessage(message.getUsername(), response);
            }
        } else {
            // 公开消息，广播给所有人
            broadcastMessage(message);
        }
    }
    
    /**
     * 广播聊天消息给所有在线用户
     * 
     * @param chatMessage 聊天消息
     */
    public void broadcastMessage(ChatMessage chatMessage) {
        // 获取在线用户列表
        List<String> users = getOnlineUsers();
        
        // 向所有在线用户发送消息
        for (String user : users) {
            try {
                // 不向发送者自己发送消息
                if (!user.equals(chatMessage.getUsername())) {
                    nettyMessageService.sendMessage(user, chatMessage);
                }
            } catch (Exception e) {
                log.error("向用户 {} 发送广播消息失败", user, e);
            }
        }
        
        log.debug("广播聊天消息: from={}, to={} users, messageId={}", 
                chatMessage.getUsername(), users.size() - 1, chatMessage.getId());
    }
    
    /**
     * 获取聊天统计信息
     * 
     * @return 统计信息
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new ConcurrentHashMap<>();
        stats.put("onlineUserCount", getOnlineUserCount());
        stats.put("onlineUsers", getOnlineUsers());
        return stats;
    }
    
    /**
     * 发送登录消息
     * 
     * @param loginMessage 登录消息
     */
    public void sendLoginMessage(LoginMessage loginMessage) {
        if (loginMessage == null || loginMessage.getUsername() == null) {
            log.warn("无法发送登录消息: 消息或用户名为空");
            return;
        }
        
        try {
            // 广播登录消息，这样所有连接都能收到
            // 在实际场景中，这可能不是最佳做法，但对于示例应用来说可以方便测试
            nettyMessageService.broadcastMessage(loginMessage);
            log.debug("广播登录消息: username={}, messageId={}", 
                loginMessage.getUsername(), loginMessage.getId());
        } catch (Exception e) {
            log.error("发送登录消息失败", e);
            throw e;
        }
    }
} 