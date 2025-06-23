package org.dw.netty.sample.message;


import org.dw.netty.common.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 心跳消息
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description HeartbeatMessage
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class HeartbeatMessage extends AbstractMessage {
    
    /**
     * 客户端ID
     */
    private String clientId;
    
    /**
     * 客户端版本
     */
    private String version;
    
    /**
     * 客户端状态
     */
    private String status = "alive";
    
    public HeartbeatMessage() {
        super();
    }
    
    public HeartbeatMessage(String clientId) {
        super();
        this.clientId = clientId;
    }
    
    public HeartbeatMessage(String clientId, String version) {
        super();
        this.clientId = clientId;
        this.version = version;
    }
} 