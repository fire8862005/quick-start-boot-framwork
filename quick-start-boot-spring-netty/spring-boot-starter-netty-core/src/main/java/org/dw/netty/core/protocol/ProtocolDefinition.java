package org.dw.netty.core.protocol;

import io.netty.channel.socket.SocketChannel;

/**
 * 协议定义。
 * <p>
 * 统一描述一个静态协议的完整运行时能力：元数据、pipeline 装配、异常响应和错误后连接策略。
 */
public interface ProtocolDefinition {

    /**
     * 返回协议元数据。
     */
    ProtocolMetadata metadata();

    /**
     * 按协议定义装配当前连接的 pipeline。
     */
    void configure(SocketChannel ch, ProtocolRuntimeContext context);

    /**
     * 将统一异常上下文转换为当前协议下的合法错误响应对象。
     */
    Object buildErrorResponse(ProtocolErrorContext context);

    /**
     * 当前协议在发送错误响应后是否需要关闭连接。
     */
    default boolean shouldCloseAfterErrorWrite() {
        return false;
    }
}
