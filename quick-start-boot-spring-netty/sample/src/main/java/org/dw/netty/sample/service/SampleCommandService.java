package org.dw.netty.sample.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionStage;

import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例命令服务。
 * <p>
 * 负责 Sample HTTP 命令接口所需的业务编排、参数校验与错误响应构造， 与纯查询场景解耦，避免继续堆叠在单一门面中。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleCommandService {

    private final ChatService chatService;

    private final SampleAccountService sampleAccountService;

    private final SampleSessionService sampleSessionService;

    /**
     * 发送私聊消息。
     */
    public CompletionStage<Map<String, Object>> sendDirectMessage(String sender, String targetUser, String content) {
        validateHasText(sender, "发送者不能为空");
        validateHasText(targetUser, "目标用户不能为空");
        validateHasText(content, "消息内容不能为空");
        validateOnlineUser(sender, "发送者不在线", Map.of("sender", sender));

        ChatMessage chatMessage = new ChatMessage(sender, content, targetUser);
        return chatService.sendPrivateMessage(chatMessage).thenApply(result -> {
            if (!result.successful()) {
                throw badRequest("目标用户不在线", Map.of("sender", sender, "targetUser", targetUser));
            }
            return Map.of("success", true, "message", "消息发送成功", "sender", sender, "targetUser", targetUser, "messageId",
                    chatMessage.getId(), "timestamp", System.currentTimeMillis());
        });
    }

    /**
     * 发送广播消息。
     */
    public CompletionStage<Map<String, Object>> broadcastMessage(String username, String content) {
        validateHasText(username, "用户名不能为空");
        validateHasText(content, "消息内容不能为空");
        validateOnlineUser(username, "发送者不在线", Map.of("username", username));

        ChatMessage chatMessage = new ChatMessage(username, content);
        return chatService.broadcastMessage(chatMessage).thenApply(result -> {
            if (result.succeededCount() != result.attemptedCount()) {
                throw badRequest("部分广播消息投递失败",
                        Map.of("attemptedCount", result.attemptedCount(), "succeededCount", result.succeededCount()));
            }
            return Map.of("success", true, "message", "广播消息发送成功", "messageId", chatMessage.getId(), "attemptedCount",
                    result.attemptedCount(), "succeededCount", result.succeededCount(), "timestamp",
                    System.currentTimeMillis());
        });
    }

    /**
     * 强制示例用户下线。
     */
    public CompletionStage<Map<String, Object>> forceLogout(String username) {
        validateHasText(username, "用户名不能为空");

        ResponseMessage logoutMessage = ResponseMessage
            .success(Map.of("type", "force_logout", "reason", "管理员强制下线", "timestamp", System.currentTimeMillis()));
        return sampleSessionService.sendMessageToUser(username, logoutMessage).thenApply(result -> {
            if (!result.successful()) {
                throw badRequest("示例用户不在线", Map.of("username", username));
            }
            sampleSessionService.logout(username);
            return Map.of("success", true, "message", "用户已强制下线", "username", username, "timestamp",
                    System.currentTimeMillis());
        });
    }

    /**
     * 执行模拟登录。
     */
    public CompletionStage<Map<String, Object>> mockLogin(String username) {
        String password = sampleAccountService.getSamplePassword(username);
        if (password == null) {
            throw badRequest("示例账号不存在", Map.of("supportedUsers", sampleAccountService.getSupportedUsernames()));
        }

        LoginMessage loginMessage = new LoginMessage(username, password);
        return sampleSessionService.broadcast(loginMessage).thenApply(result -> {
            if (!result.successful()) {
                throw badRequest("登录消息广播失败", Map.of("username", username));
            }
            sampleSessionService.registerMockSession(username, "web", "1.0.0", "test-device");
            log.info("模拟用户 {} 登录成功并登记示例会话", username);
            return Map.of("success", true, "message", "测试登录消息已广播，示例会话已登记", "username", username, "password", password,
                    "messageId", loginMessage.getId(), "timestamp", System.currentTimeMillis(), "note",
                    "真正的登录应由客户端直接发送登录消息到Netty服务器");
        });
    }

    /**
     * 校验指定示例用户当前是否在线。
     */
    private void validateOnlineUser(String username, String errorMessage, Map<String, Object> extraFields) {
        if (!sampleSessionService.isUserOnline(username)) {
            throw badRequest(errorMessage, extraFields);
        }
    }

    private void validateHasText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw badRequest(message, Map.of());
        }
    }

    private SampleRequestException badRequest(String errorMessage, Map<String, Object> extraFields) {
        LinkedHashMap<String, Object> responseBody = new LinkedHashMap<>();
        responseBody.put("error", errorMessage);
        responseBody.putAll(extraFields);
        responseBody.put("timestamp", System.currentTimeMillis());
        return new SampleRequestException(responseBody);
    }

}
