package org.dw.netty.codec.impl;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.dw.netty.codec.MessageDecoder;
import org.dw.netty.codec.MessageEncoder;
import org.dw.netty.message.Message;
import org.springframework.stereotype.Component;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 字符串编解码器
 * 使用 Netty 的 StringDecoder 和 StringEncoder
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description StringCodec
 */
@Slf4j
@Component
public class StringCodec implements MessageDecoder, MessageEncoder {
    
    private final StringDecoder stringDecoder;
    private final StringEncoder stringEncoder;
    
    public StringCodec() {
        this.stringDecoder = new StringDecoder(StandardCharsets.UTF_8);
        this.stringEncoder = new StringEncoder(StandardCharsets.UTF_8);
    }
    
    @Override
    public String getCodecName() {
        return "StringCodec";
    }
    
    @Override
    public CodecType getCodecType() {
        return CodecType.CODEC;
    }
    
    @Override
    public int getPriority() {
        return 50; // 中等优先级
    }
    
    @Override
    public void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        if (!in.isReadable()) {
            return;
        }
        
        try {
            // 使用 Netty 的字符串解码器
            List<Object> stringOut = new java.util.ArrayList<>();
            stringDecoder.decode(ctx, in, stringOut);
            
            // 处理解码后的字符串
            for (Object obj : stringOut) {
                if (obj instanceof String) {
                    String message = (String) obj;
                    log.debug("解码字符串消息: {}", message);
                    
                    // 尝试解析为 JSON 消息
                    try {
                        // 这里可以根据需要解析为具体的消息类型
                        // 暂时将字符串作为消息内容
                        out.add(message);
                    } catch (Exception e) {
                        log.warn("字符串消息解析失败: {}", e.getMessage());
                        // 如果解析失败，仍然传递原始字符串
                        out.add(message);
                    }
                } else {
                    // 如果不是字符串，直接传递
                    out.add(obj);
                }
            }
            
        } catch (Exception e) {
            log.error("字符串解码失败: {}", e.getMessage(), e);
            throw e;
        }
    }
    
    @Override
    public void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        if (msg == null) {
            return;
        }
        
        try {
            // 将消息转换为字符串
            String messageString = msg.toString();
            log.debug("编码字符串消息: {}", messageString);
            
            // 使用 Netty 的字符串编码器
            List<Object> encodedOut = new java.util.ArrayList<>();
            stringEncoder.encode(ctx, messageString, encodedOut);
            
            // 将编码后的内容写入输出缓冲区
            for (Object obj : encodedOut) {
                if (obj instanceof ByteBuf) {
                    ByteBuf buf = (ByteBuf) obj;
                    try {
                        out.writeBytes(buf);
                    } finally {
                        buf.release();
                    }
                }
            }
            
            log.debug("字符串编码成功");
            
        } catch (Exception e) {
            log.error("字符串编码失败: {}", e.getMessage(), e);
            throw e;
        }
    }
    
    @Override
    public boolean supportsDecode(Class<? extends Message> messageType) {
        return true; // 支持所有消息类型
    }
    
    @Override
    public boolean supportsEncode(Class<? extends Message> messageType) {
        return true; // 支持所有消息类型
    }
} 