package org.dw.netty.codec.impl;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.codec.MessageDecoder;
import org.dw.netty.codec.MessageEncoder;
import org.dw.netty.message.Message;
import org.springframework.stereotype.Component;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * JSON消息编解码器示例实现
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description JsonMessageCodec
 */
@Slf4j
@Component
public class JsonMessageCodec implements MessageDecoder, MessageEncoder {
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Override
    public String getCodecName() {
        return "JsonMessageCodec";
    }
    
    @Override
    public CodecType getCodecType() {
        return CodecType.CODEC;
    }
    
    @Override
    public int getPriority() {
        return 10; // 高优先级
    }
    
    @Override
    public void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        if (!in.isReadable()) {
            return;
        }
        
        // 读取消息长度（4字节）
        if (in.readableBytes() < 4) {
            return;
        }
        
        in.markReaderIndex();
        int messageLength = in.readInt();
        
        // 检查是否有足够的字节可读
        if (in.readableBytes() < messageLength) {
            in.resetReaderIndex();
            return;
        }
        
        // 读取消息内容
        byte[] messageBytes = new byte[messageLength];
        in.readBytes(messageBytes);
        
        // 解析JSON消息
        String jsonMessage = new String(messageBytes, StandardCharsets.UTF_8);
        log.debug("解码JSON消息: {}", jsonMessage);
        
        try {
            // 这里需要根据实际的消息类型进行反序列化
            // 由于Message是接口，这里只是示例，实际使用时需要具体的消息类型
            // Message message = objectMapper.readValue(jsonMessage, Message.class);
            // out.add(message);
            
            // 临时方案：将JSON字符串作为消息内容
            out.add(jsonMessage);
        } catch (Exception e) {
            log.error("JSON解码失败: {}", e.getMessage(), e);
        }
    }
    
    @Override
    public void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        if (msg == null) {
            return;
        }
        
        try {
            // 将消息序列化为JSON
            String jsonMessage = objectMapper.writeValueAsString(msg);
            byte[] messageBytes = jsonMessage.getBytes(StandardCharsets.UTF_8);
            
            // 写入消息长度
            out.writeInt(messageBytes.length);
            // 写入消息内容
            out.writeBytes(messageBytes);
            
            log.debug("编码JSON消息: {}", jsonMessage);
        } catch (Exception e) {
            log.error("JSON编码失败: {}", e.getMessage(), e);
            throw e;
        }
    }
    
    @Override
    public boolean supportsDecode(Class<? extends Message> messageType) {
        // 支持所有Message类型
        return true;
    }
    
    @Override
    public boolean supportsEncode(Class<? extends Message> messageType) {
        // 支持所有Message类型
        return true;
    }
} 