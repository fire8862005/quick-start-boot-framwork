package org.dw.netty.api.message;

/**
 * 统一业务消息公开基类。
 * <p>
 * 业务消息默认推荐继承该基类，而不是直接依赖框架内部实现包。
 */
public abstract class AbstractMessage extends org.dw.netty.common.message.AbstractMessage implements Message {

    /**
     * 默认构造函数。
     */
    protected AbstractMessage() {
        super();
    }

    /**
     * 使用指定消息ID构造。
     */
    protected AbstractMessage(String id) {
        super(id);
    }

    /**
     * 使用指定消息ID和时间戳构造。
     */
    protected AbstractMessage(String id, long timestamp) {
        super(id, timestamp);
    }
}
