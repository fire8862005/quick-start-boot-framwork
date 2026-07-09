package org.dw.netty.api.constant;

import io.netty.buffer.ByteBuf;
import io.netty.util.AttributeKey;

/**
 * Netty Channel 属性键公开常量。
 * <p>
 * 这些 key 是运行时和公开上下文读取连接信息时的统一口径。
 */
public final class ChannelAttributes {

    public static final AttributeKey<ByteBuf> BUFFERED_DATA =
            AttributeKey.valueOf("BUFFERED_DATA");

    public static final AttributeKey<String> CONNECTION_ID =
            AttributeKey.valueOf("connectionId");

    public static final AttributeKey<String> TRACE_ID =
            AttributeKey.valueOf("traceId");

    public static final AttributeKey<String> PROTOCOL_TYPE =
            AttributeKey.valueOf("PROTOCOL_TYPE");

    public static final AttributeKey<String> CURRENT_MESSAGE_ID =
            AttributeKey.valueOf("CURRENT_MESSAGE_ID");

    public static final AttributeKey<String> CURRENT_MESSAGE_TYPE =
            AttributeKey.valueOf("CURRENT_MESSAGE_TYPE");

    private ChannelAttributes() {
    }
}
