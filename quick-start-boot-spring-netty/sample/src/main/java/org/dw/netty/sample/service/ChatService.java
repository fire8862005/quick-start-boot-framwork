package org.dw.netty.sample.service;

import java.util.List;

import org.dw.netty.sample.message.ChatMessage;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天服务类。
 * <p>
 * 仅负责 Sample 聊天消息的私聊发送与群聊广播，
 * 在线状态查询统一收口到 {@link SampleSessionService}，避免继续在聊天服务中混入只读状态聚合职责。
 *
 * @author praying
 * @date 2024/06/26
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final SampleSessionService sampleSessionService;

    /**
     * 发送私聊消息。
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
        if (sampleSessionService.sendMessageToUser(targetUser, message)) {
            log.debug("发送私聊消息: from={}, to={}, messageId={}",
                    message.getUsername(), targetUser, message.getId());
            return true;
        }

        log.warn("无法发送私聊消息, 用户不在线: {}", targetUser);
        return false;
    }

    /**
     * 广播消息。
     *
     * @param chatMessage 聊天消息
     */
    public void broadcastMessage(ChatMessage chatMessage) {
        if (chatMessage == null) {
            log.warn("广播消息为空");
            return;
        }

        List<String> onlineUsersSnapshot = sampleSessionService.getOnlineUsers();
        for (String user : onlineUsersSnapshot) {
            if (!user.equals(chatMessage.getUsername())) {
                sampleSessionService.sendMessageToUser(user, chatMessage);
            }
        }
        log.debug("广播聊天消息: from={}, count={}, messageId={}",
                chatMessage.getUsername(), onlineUsersSnapshot.size(), chatMessage.getId());
    }
}
