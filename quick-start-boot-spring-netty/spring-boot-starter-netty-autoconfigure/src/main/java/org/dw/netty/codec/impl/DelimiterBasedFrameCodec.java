package org.dw.netty.codec.impl;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.codec.MessageDecoder;
import org.dw.netty.codec.MessageEncoder;
import org.dw.netty.message.Message;
import org.springframework.stereotype.Component;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 基于分隔符的帧编解码器
 * 使用 Netty 的 DelimiterBasedFrameDecoder
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description DelimiterBasedFrameCodec
 */
@Slf4j
@Component
public class DelimiterBasedFrameCodec implements MessageDecoder, MessageEncoder {
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DelimiterBasedFrameDecoder frameDecoder;
    
    // 分隔符配置
    private static final int MAX_FRAME_LENGTH = 65535; // 最大帧长度
    private static final String DELIMITER = "\n"; // 分隔符
    private static final ByteBuf DELIMITER_BUF = Unpooled.copiedBuffer(DELIMITER, StandardCharsets.UTF_8);
    
    public DelimiterBasedFrameCodec() {
        // 创建分隔符帧解码器
        this.frameDecoder = new DelimiterBasedFrameDecoder(
            MAX_FRAME_LENGTH,
            DELIMITER_BUF
        );
    }
    
    @Override
    public String getCodecName() {
        return "DelimiterBasedFrameCodec";
    }
    
    @Override
    public CodecType getCodecType() {
        return CodecType.CODEC;
    }
    
    @Override
    public int getPriority() {
        return 20; // 较高优先级
    }
    
    @Override
    public void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        if (!in.isReadable()) {
            return;
        }
        
        try {
            // 使用 Netty 的分隔符帧解码器
            List<Object> frameOut = new java.util.ArrayList<>();
            frameDecoder.decode(ctx, in, frameOut);
            
            // 处理解码后的帧
            for (Object frame : frameOut) {
                if (frame instanceof ByteBuf) {
                    ByteBuf frameBuf = (ByteBuf) frame;
                    try {
                        // 将 ByteBuf 转换为字符串
                        String frameString = frameBuf.toString(StandardCharsets.UTF_8);
                        log.debug("解码分隔符帧消息: {}", frameString);
                        
                        // 尝试解析为 JSON 消息
                        try {
                            // 这里可以根据需要解析为具体的消息类型
                            // 暂时将字符串作为消息内容
                            out.add(frameString);
                        } catch (Exception e) {
                            log.warn("分隔符帧消息解析失败: {}", e.getMessage());
                            // 如果解析失败，仍然传递原始字符串
                            out.add(frameString);
                        }
                        
                    } finally {
                        frameBuf.release();
                    }
                } else {
                    // 如果不是 ByteBuf，直接传递
                    out.add(frame);
                }
            }
            
        } catch (Exception e) {
            log.error("分隔符帧解码失败: {}", e.getMessage(), e);
            throw e;
        }
    }
    
    @Override
    public void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
        if (msg == null) {
            return;
        }
        
        try {
            // 将消息序列化为 JSON
            String jsonString = objectMapper.writeValueAsString(msg);
            log.debug("编码分隔符帧消息: {}", jsonString);
            
            // 添加分隔符
            String messageWithDelimiter = jsonString + DELIMITER;
            byte[] messageBytes = messageWithDelimiter.getBytes(StandardCharsets.UTF_8);
            
            // 写入消息内容
            out.writeBytes(messageBytes);
            
            log.debug("分隔符帧编码成功，数据长度: {}", messageBytes.length);
            
        } catch (Exception e) {
            log.error("分隔符帧编码失败: {}", e.getMessage(), e);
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
    
    /**
     * 获取分隔符配置信息
     */
    public String getDelimiterConfig() {
        return String.format(
            "DelimiterBasedFrameCodec{maxFrameLength=%d, delimiter='%s'}",
            MAX_FRAME_LENGTH, DELIMITER
        );
    }
} 