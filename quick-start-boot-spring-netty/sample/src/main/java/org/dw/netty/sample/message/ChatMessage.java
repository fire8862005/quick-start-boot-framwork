package org.dw.netty.sample.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import org.dw.netty.common.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 聊天消息
 * <p>
 * 用于客户端和服务器之间传递聊天内容。
 *
 * @author praying
 * @date 2024/06/26
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("chat")
public class ChatMessage extends AbstractMessage {
    
    /**
     * 发送者用户名
     */
    private String username;
    
    /**
     * 消息内容
     */
    private String content;
    
    /**
     * 目标用户（私聊时使用）
     */
    private String targetUser;
    
    /**
     * 聊天类型："public"表示公开消息，"private"表示私聊消息
     */
    private String chatType = "public";


    /**
     * 默认构造函数，必须保留以支持Jackson反序列化
     */
    public ChatMessage() {
        super();
    }
    
    /**
     * 构造聊天消息（广播）
     * 
     * @param username 发送者用户名
     * @param content 消息内容
     */
    public ChatMessage(String username, String content) {
        super();
        this.username = username;
        this.content = content;
        this.targetUser = null; // 广播消息没有特定目标
        this.chatType = "public";
    }
    
    /**
     * 构造聊天消息（私聊）
     * 
     * @param username 发送者用户名
     * @param content 消息内容
     * @param targetUser 目标用户
     */
    public ChatMessage(String username, String content, String targetUser) {
        super();
        this.username = username;
        this.content = content;
        this.targetUser = targetUser;
        this.chatType = "private";
    }

} 