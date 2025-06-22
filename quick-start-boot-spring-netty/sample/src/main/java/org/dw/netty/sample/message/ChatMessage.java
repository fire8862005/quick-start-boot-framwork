package org.dw.netty.sample.message;

import org.dw.netty.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 聊天消息
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ChatMessage
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ChatMessage extends AbstractMessage {
    
    /**
     * 用户名
     */
    private String username;
    
    /**
     * 聊天内容
     */
    private String content;
    
    /**
     * 目标用户（私聊时使用）
     */
    private String targetUser;
    
    /**
     * 消息类型：public（群聊）、private（私聊）
     */
    private String type = "public";
    
    public ChatMessage() {
        super();
    }
    
    public ChatMessage(String username, String content) {
        super();
        this.username = username;
        this.content = content;
    }
    
    public ChatMessage(String username, String content, String targetUser) {
        super();
        this.username = username;
        this.content = content;
        this.targetUser = targetUser;
        this.type = "private";
    }
} 