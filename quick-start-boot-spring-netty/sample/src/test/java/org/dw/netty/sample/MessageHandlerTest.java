package org.dw.netty.sample;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.service.ChatService;
import org.dw.netty.sample.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 消息处理器测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description MessageHandlerTest
 */
@SpringBootTest
@ActiveProfiles("test")
class MessageHandlerTest {

    @Autowired
    private UserService userService;

    @Autowired
    private ChatService chatService;

    @Test
    void testUserAuthentication() {
        // 测试用户认证
        assertTrue(userService.authenticateUser("user1", "password123"));
        assertTrue(userService.authenticateUser("user2", "password456"));
        assertTrue(userService.authenticateUser("admin", "admin123"));
        
        assertFalse(userService.authenticateUser("user1", "wrongpassword"));
        assertFalse(userService.authenticateUser("nonexistent", "password"));
    }

    @Test
    void testChatMessageCreation() {
        // 测试聊天消息创建
        ChatMessage message = new ChatMessage("user1", "Hello World");
        assertEquals("user1", message.getUsername());
        assertEquals("Hello World", message.getContent());
        assertEquals("public", message.getType());
        
        ChatMessage privateMessage = new ChatMessage("user1", "Private message", "user2");
        assertEquals("user2", privateMessage.getTargetUser());
        assertEquals("private", privateMessage.getType());
    }

    @Test
    void testHeartbeatMessageCreation() {
        // 测试心跳消息创建
        HeartbeatMessage message = new HeartbeatMessage("client-001");
        assertEquals("client-001", message.getClientId());
        assertEquals("alive", message.getStatus());
        
        HeartbeatMessage messageWithVersion = new HeartbeatMessage("client-001", "1.0.0");
        assertEquals("1.0.0", messageWithVersion.getVersion());
    }

    @Test
    void testLoginMessageCreation() {
        // 测试登录消息创建
        LoginMessage message = new LoginMessage("user1", "password123");
        assertEquals("user1", message.getUsername());
        assertEquals("password123", message.getPassword());
        assertEquals("web", message.getClientType());
        
        LoginMessage messageWithType = new LoginMessage("user1", "password123", "mobile");
        assertEquals("mobile", messageWithType.getClientType());
    }

    @Test
    void testOnlineUserManagement() {
        // 测试在线用户管理
        assertEquals(0, chatService.getOnlineUserCount());
        
        chatService.userOnline("user1");
        assertEquals(1, chatService.getOnlineUserCount());
        assertTrue(chatService.isUserOnline("user1"));
        
        chatService.userOnline("user2");
        assertEquals(2, chatService.getOnlineUserCount());
        assertTrue(chatService.isUserOnline("user2"));
        
        chatService.userOffline("user1");
        assertEquals(1, chatService.getOnlineUserCount());
        assertFalse(chatService.isUserOnline("user1"));
        assertTrue(chatService.isUserOnline("user2"));
    }

    @Test
    void testSessionManagement() {
        // 测试会话管理
        userService.registerUserConnection("user1", "web", "1.0.0", "device-001");
        
        UserService.UserSession session = userService.getUserSession("user1");
        assertNotNull(session);
        assertEquals("user1", session.getUsername());
        assertEquals("web", session.getClientType());
        assertEquals("1.0.0", session.getClientVersion());
        assertEquals("device-001", session.getDeviceId());
        
        userService.userLogout("user1");
        assertNull(userService.getUserSession("user1"));
    }

    @Test
    void testClientInfoManagement() {
        // 测试客户端信息管理
        userService.updateClientStatus("client-001", "alive");
        userService.updateClientVersion("client-001", "1.0.0");
        
        UserService.ClientInfo clientInfo = userService.getClientInfo("client-001");
        assertNotNull(clientInfo);
        assertEquals("client-001", clientInfo.getClientId());
        assertEquals("alive", clientInfo.getStatus());
        assertEquals("1.0.0", clientInfo.getVersion());
    }
} 