package org.dw.netty.api.protocol;

import io.netty.channel.socket.SocketChannel;

/**
 * 协议定义公开 SPI。
 * <p>
 * 统一描述静态协议的元数据、pipeline 装配、错误响应与错误后连接策略。
 */
public interface ProtocolDefinition {

    ProtocolMetadata metadata();

    void configure(SocketChannel ch, ProtocolRuntimeContext context);

    Object buildErrorResponse(ProtocolErrorContext context);

    default boolean shouldCloseAfterErrorWrite() {
        return false;
    }

}
