package org.dw.netty.sample.handler;

import java.util.Map;

import org.dw.netty.api.NettyMessageService;
import org.dw.netty.handler.AbstractMessageHandler;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.ChatService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天消息处理器
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ChatMessageHandler
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMessageHandler extends AbstractMessageHandler<ChatMessage> {
    
    private final ChatService chatService;
    private final NettyMessageService nettyMessageService;
    
    @Override
    protected void doHandle(ChatMessage message) {
        log.info("处理聊天消息: {}", message);
        
        try {
            // 验证用户是否在线
            if (!chatService.isUserOnline(message.getUsername())) {
                log.warn("用户 {} 不在线，无法发送消息", message.getUsername());
                sendErrorResponse(message, "用户不在线");
                return;
            }
            
            // 处理聊天消息
            if ("private".equals(message.getType())) {
                // 私聊消息
                handlePrivateChat(message);
            } else {
                // 群聊消息
                handlePublicChat(message);
            }
            
            // 发送成功响应
            sendSuccessResponse(message);
            
        } catch (Exception e) {
            log.error("处理聊天消息失败", e);
            sendErrorResponse(message, "处理消息失败: " + e.getMessage());
        }
    }
    
    /**
     * 处理私聊消息
     */
    private void handlePrivateChat(ChatMessage message) {
        if (message.getTargetUser() == null || message.getTargetUser().trim().isEmpty()) {
            throw new IllegalArgumentException("私聊消息必须指定目标用户");
        }
        
        if (!chatService.isUserOnline(message.getTargetUser())) {
            throw new IllegalArgumentException("目标用户不在线");
        }
        
        // 发送消息给目标用户
        chatService.sendPrivateMessage(message);
        log.info("私聊消息已发送: {} -> {}", message.getUsername(), message.getTargetUser());
    }
    
    /**
     * 处理群聊消息
     */
    private void handlePublicChat(ChatMessage message) {
        // 广播消息给所有在线用户
        chatService.broadcastMessage(message);
        log.info("群聊消息已广播: {}", message.getUsername());
    }
    
    /**
     * 发送成功响应
     */
    private void sendSuccessResponse(ChatMessage message) {
        ResponseMessage response = ResponseMessage.success(
            Map.of(
                "messageId", message.getMessageId(),
                "timestamp", System.currentTimeMillis()
            ),
            message.getMessageId()
        );
        
        // 通过业务标识符发送响应
        nettyMessageService.sendMessage(message.getUsername(), response);
    }
    
    /**
     * 发送错误响应
     */
    private void sendErrorResponse(ChatMessage message, String errorMessage) {
        ResponseMessage response = ResponseMessage.error(400, errorMessage, message.getMessageId());
        nettyMessageService.sendMessage(message.getUsername(), response);
    }
} 