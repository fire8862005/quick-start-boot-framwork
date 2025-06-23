package org.dw.netty.sample.controller;

import java.util.Map;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.ChatService;
import org.dw.netty.sample.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例控制器
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description SampleController
 */
@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SampleController {

    private final NettyMessageService nettyMessageService;
    private final ChatService chatService;
    private final UserService userService;

    /**
     * 健康检查
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> health = Map.of(
            "status", "UP",
            "timestamp", System.currentTimeMillis(),
            "connections", nettyMessageService.getActiveConnectionCount(),
            "onlineUsers", chatService.getOnlineUserCount()
        );
        return ResponseEntity.ok(health);
    }
    
    /**
     * 获取连接状态
     */
    @GetMapping("/connections")
    public ResponseEntity<Map<String, Object>> getConnections() {
        Map<String, Object> connections = Map.of(
            "activeConnections", nettyMessageService.getActiveConnectionCount(),
            "onlineUsers", chatService.getOnlineUsers(),
            "onlineUserCount", chatService.getOnlineUserCount(),
            "timestamp", System.currentTimeMillis()
        );
        return ResponseEntity.ok(connections);
    }
    
    /**
     * 发送消息给指定用户
     */
    @PostMapping("/send/{username}")
    public ResponseEntity<Map<String, Object>> sendMessage(
            @PathVariable String username,
            @RequestBody Map<String, Object> request) {
        
        try {
            String content = (String) request.get("content");
            String targetUser = (String) request.get("targetUser");
            
            if (content == null || content.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "error", "消息内容不能为空"
                ));
            }
            
            // 创建聊天消息
            ChatMessage chatMessage = new ChatMessage(username, content, targetUser);
            
            // 发送消息
            chatService.sendChatMessage(username, chatMessage);
            
            Map<String, Object> response = Map.of(
                "success", true,
                "message", "消息发送成功",
                "messageId", chatMessage.getId(),
                "timestamp", System.currentTimeMillis()
            );
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("发送消息失败", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "error", "发送消息失败: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 广播消息
     */
    @PostMapping("/broadcast")
    public ResponseEntity<Map<String, Object>> broadcastMessage(
            @RequestBody Map<String, Object> request) {
        
        try {
            String username = (String) request.get("username");
            String content = (String) request.get("content");
            
            if (username == null || content == null) {
                return ResponseEntity.badRequest().body(Map.of(
                    "error", "用户名和消息内容不能为空"
                ));
            }
            
            // 创建广播消息
            ChatMessage chatMessage = new ChatMessage(username, content);
            
            // 广播消息
            chatService.broadcastMessage(chatMessage);
            
            Map<String, Object> response = Map.of(
                "success", true,
                "message", "广播消息发送成功",
                "messageId", chatMessage.getId(),
                "timestamp", System.currentTimeMillis()
            );
            
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("广播消息失败", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "error", "广播消息失败: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 获取用户信息
     */
    @GetMapping("/user/{username}")
    public ResponseEntity<Map<String, Object>> getUserInfo(@PathVariable String username) {
        try {
            UserService.UserSession session = userService.getUserSession(username);
            
            if (session == null) {
                return ResponseEntity.notFound().build();
            }
            
            Map<String, Object> userInfo = Map.of(
                "username", session.getUsername(),
                "sessionId", session.getSessionId(),
                "clientType", session.getClientType(),
                "clientVersion", session.getClientVersion(),
                "deviceId", session.getDeviceId(),
                "loginTime", session.getLoginTime(),
                "lastActiveTime", session.getLastActiveTime(),
                "online", true
            );
            
            return ResponseEntity.ok(userInfo);
            
        } catch (Exception e) {
            log.error("获取用户信息失败", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "error", "获取用户信息失败: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 强制用户下线
     */
    @PostMapping("/user/{username}/logout")
    public ResponseEntity<Map<String, Object>> forceLogout(@PathVariable String username) {
        try {
            // 创建登出消息
            ResponseMessage logoutMessage = ResponseMessage.success(
                Map.of(
                    "type", "force_logout",
                    "reason", "管理员强制下线",
                    "timestamp", System.currentTimeMillis()
                )
            );
            // 创建聊天消息
            ChatMessage chatMessage = new ChatMessage(username, logoutMessage.toString(), username);
            // 发送登出消息
            chatService.sendChatMessage(username, chatMessage);
            
            // 清理用户会话
            userService.userLogout(username);
            chatService.userOffline(username);
            
            Map<String, Object> response = Map.of(
                "success", true,
                "message", "用户已强制下线",
                "username", username,
                "timestamp", System.currentTimeMillis()
            );
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("强制用户下线失败", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "error", "强制用户下线失败: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 测试接口
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, Object>> test() {
        Map<String, Object> test = Map.of(
            "message", "Netty Starter 示例服务运行正常",
            "timestamp", System.currentTimeMillis(),
            "version", "1.0.0"
        );
        return ResponseEntity.ok(test);
    }

    /**
     * 模拟登录消息发送（测试接口）
     * <p>
     * 注意：此接口仅用于测试，它会广播一个登录消息到所有连接
     * 真正的登录应由客户端直接发送登录消息到Netty服务器
     */
    @PostMapping("/login/{username}")
    public ResponseEntity<Map<String, Object>> login(
            @PathVariable String username) {
        
        try {
            // 创建登录消息（测试用途）
            LoginMessage loginMessage = new LoginMessage(username, "password123");
            
            // 广播登录消息
            chatService.sendLoginMessage(loginMessage);
            
            // 模拟用户登录成功后的操作
            // 注意：这里只是为了测试，实际应该由LoginMessageHandler处理
            userService.login(username, "password123");
            userService.registerUserConnection(username, "web", "1.0.0", "test-device");
            chatService.userOnline(username);
            log.info("模拟用户 {} 登录成功并标记为在线", username);
            
            Map<String, Object> response = Map.of(
                "success", true,
                "message", "测试登录消息已广播，用户已标记为在线",
                "messageId", loginMessage.getId(),
                "timestamp", System.currentTimeMillis(),
                "note", "真正的登录应由客户端直接发送登录消息到Netty服务器"
            );
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("发送登录消息失败", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "error", "发送登录消息失败: " + e.getMessage()
            ));
        }
    }
}