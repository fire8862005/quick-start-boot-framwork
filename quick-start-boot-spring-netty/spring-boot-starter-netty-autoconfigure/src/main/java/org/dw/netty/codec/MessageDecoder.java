package org.dw.netty.codec;

import java.util.List;

import org.dw.netty.message.Message;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;

/**
 * 消息解码器接口
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description MessageDecoder
 */
public interface MessageDecoder extends MessageCodec {
    
    /**
     * 解码消息
     * 
     * @param ctx 通道上下文
     * @param in 输入缓冲区
     * @param out 输出消息列表
     * @throws Exception 解码异常
     */
    void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception;
    
    /**
     * 判断是否支持解码指定类型的消息
     * 
     * @param messageType 消息类型
     * @return 是否支持
     */
    default boolean supportsDecode(Class<? extends Message> messageType) {
        return true;
    }
    
    @Override
    default CodecType getCodecType() {
        return CodecType.DECODER;
    }
} 