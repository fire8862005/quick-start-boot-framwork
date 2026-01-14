package org.dw.netty.common.message;

import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/**
 * 消息抽象基类，提供Message接口的标准实现
 * <p>
 * 业务消息可以选择继承此类或直接实现Message接口。
 * 继承此类可以获得ID和时间戳的默认实现，简化开发。
 *
 * @author praying
 * @date 2024/07/15
 */
@Getter
@Setter
public abstract class AbstractMessage implements Message {

    /**
     * 消息ID
     */
    private String id;

    /**
     * 消息时间戳
     */
    private long timestamp;

    /**
     * 默认构造函数，自动生成ID和时间戳
     */
    protected AbstractMessage() {
        this.id = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * 构造函数，使用指定的ID
     *
     * @param id 消息ID
     */
    protected AbstractMessage(String id) {
        this.id = id;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * 构造函数，使用指定的ID和时间戳
     *
     * @param id 消息ID
     * @param timestamp 时间戳
     */
    protected AbstractMessage(String id, long timestamp) {
        this.id = id;
        this.timestamp = timestamp;
    }

    public Class<? extends Message> getMessageType() {
        return this.getClass();
    }

    public String getTraceId() {
        return null;
    }
}