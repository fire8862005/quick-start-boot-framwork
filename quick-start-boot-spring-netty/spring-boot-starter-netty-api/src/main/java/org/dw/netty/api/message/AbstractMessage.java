package org.dw.netty.api.message;

import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/**
 * 公开消息抽象基类。
 * <p>
 * 提供 ID、时间戳和运行时消息类型的默认实现，业务消息可直接继承。
 */
@Getter
@Setter
public abstract class AbstractMessage implements Message {

    /**
     * 消息唯一标识。
     */
    private String id;

    /**
     * 消息创建时间戳。
     */
    private long timestamp;

    protected AbstractMessage() {
        this(UUID.randomUUID().toString(), System.currentTimeMillis());
    }

    protected AbstractMessage(String id) {
        this(id, System.currentTimeMillis());
    }

    protected AbstractMessage(String id, long timestamp) {
        this.id = id;
        this.timestamp = timestamp;
    }

    @Override
    public Class<? extends Message> getMessageType() {
        return getClass();
    }

    @Override
    public String getTraceId() {
        return null;
    }

}
