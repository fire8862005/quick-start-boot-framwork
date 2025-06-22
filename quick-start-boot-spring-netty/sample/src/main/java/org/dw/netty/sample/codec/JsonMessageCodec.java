package org.dw.netty.sample.codec;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.codec.MessageDecoder;
import org.dw.netty.codec.MessageEncoder;
import org.dw.netty.message.Message;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.springframework.stereotype.Component;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * JSON 消息编解码器
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description JsonMessageCodec
 */
@Slf4j
@Component
public class JsonMessageCodec implements MessageDecoder, MessageEncoder {
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    // 消息类型映射
    private final Map<String, Class<? extends Message>> messageTypeMap = Map.of(
        "chat", ChatMessage.class,
        "heartbeat", HeartbeatMessage.class,
        "login", LoginMessage.class,
        "response", ResponseMessage.class
    );
    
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
        return 100; // 默认优先级
    }
    
    @Override
    public void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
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
        String jsonString = new String(messageBytes, StandardCharsets.UTF_8);
        log.debug("解码 JSON 消息: {}", jsonString);
        
        try {
            // 先解析为 Map 获取消息类型
            Map<String, Object> messageMap = objectMapper.readValue(jsonString, Map.class);
            String messageType = (String) messageMap.get("messageType");
            
            if (messageType == null) {
                throw new IllegalArgumentException("消息类型不能为空");
            }
            
            // 根据消息类型获取对应的类
            Class<? extends Message> messageClass = messageTypeMap.get(messageType);
            if (messageClass == null) {
                throw new IllegalArgumentException("不支持的消息类型: " + messageType);
            }
            
            // 反序列化为具体的消息对象
            Message message = objectMapper.readValue(jsonString, messageClass);
            out.add(message);
            
            log.debug("消息解码成功: {}", message);
            
        } catch (Exception e) {
            log.error("JSON 消息解码失败", e);
            throw e;
        }
    }
    
    @Override
    public void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        if (msg == null) {
            return;
        }
        
        try {
            // 将消息序列化为JSON
            String jsonString = objectMapper.writeValueAsString(msg);
            log.debug("编码 JSON 消息: {}", jsonString);
            
            byte[] messageBytes = jsonString.getBytes(StandardCharsets.UTF_8);
            
            // 写入消息长度
            out.writeInt(messageBytes.length);
            // 写入消息内容
            out.writeBytes(messageBytes);
            
            log.debug("消息编码成功，数据长度: {}", messageBytes.length);
            
        } catch (Exception e) {
            log.error("JSON 消息编码失败", e);
            throw e;
        }
    }
    
    @Override
    public boolean supportsDecode(Class<? extends Message> messageType) {
        // 支持所有已注册的消息类型
        return messageTypeMap.containsValue(messageType);
    }
    
    @Override
    public boolean supportsEncode(Class<? extends Message> messageType) {
        // 支持所有已注册的消息类型
        return messageTypeMap.containsValue(messageType);
    }
} 