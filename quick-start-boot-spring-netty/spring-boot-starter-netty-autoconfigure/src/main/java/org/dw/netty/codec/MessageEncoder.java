package org.dw.netty.codec;

import org.dw.netty.message.Message;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;

/**
 * 消息编码器接口
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description MessageEncoder
 */
public interface MessageEncoder extends MessageCodec {
    
    /**
     * 编码消息
     * 
     * @param ctx 通道上下文
     * @param msg 待编码的消息
     * @param out 输出缓冲区
     * @throws Exception 编码异常
     */
    void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception;
    
    /**
     * 判断是否支持编码指定类型的消息
     * 
     * @param messageType 消息类型
     * @return 是否支持
     */
    default boolean supportsEncode(Class<? extends Message> messageType) {
        return true;
    }
    
    @Override
    default CodecType getCodecType() {
        return CodecType.ENCODER;
    }
} 