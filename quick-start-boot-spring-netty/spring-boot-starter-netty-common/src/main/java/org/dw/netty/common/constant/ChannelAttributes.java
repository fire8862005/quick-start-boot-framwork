package org.dw.netty.common.constant;

import io.netty.buffer.ByteBuf;
import io.netty.util.AttributeKey;

/**
 * 通道属性键
 * <p>
 * 存储在Netty通道上的属性键常量。
 * 
 * @author praying
 * @date 2024/07/15
 */
public final class ChannelAttributes {
    
    /**
     * 不允许实例化
     */
    private ChannelAttributes() {}
    
    /**
     * 缓冲数据属性键
     * <p>
     * 用于在帧解码或消息转换过程中临时存储通道上的缓冲数据。
     */
    public static final AttributeKey<ByteBuf> BUFFERED_DATA = 
            AttributeKey.valueOf("BUFFERED_DATA");

    /**
     * 连接ID属性键，用于在通道中存储连接ID
     */
    public static final AttributeKey<String> CONNECTION_ID =
            AttributeKey.valueOf("connectionId");

    /**
     * 分布式链路ID属性键
     */
    public static final AttributeKey<String> TRACE_ID =
            AttributeKey.valueOf("traceId");

    /**
     * 协议类型属性键
     * <p>
     * 用于在 Channel 属性中记录当前静态装配的协议类型，
     * 方便后续处理器获取运行时协议信息。
     */
    public static final AttributeKey<String> PROTOCOL_TYPE =
            AttributeKey.valueOf("PROTOCOL_TYPE");
            
    /**
     * 当前消息ID属性键
     * <p>
     * 用于在处理请求时存储当前正在处理的消息ID，
     * 方便在异常处理时识别消息上下文。
     */
    public static final AttributeKey<String> CURRENT_MESSAGE_ID =
            AttributeKey.valueOf("CURRENT_MESSAGE_ID");
            
    /**
     * 当前消息类型属性键
     * <p>
     * 用于在处理请求时存储当前正在处理的消息类型，
     * 方便在异常处理时生成合适的错误响应。
     */
    public static final AttributeKey<String> CURRENT_MESSAGE_TYPE =
            AttributeKey.valueOf("CURRENT_MESSAGE_TYPE");
} 
