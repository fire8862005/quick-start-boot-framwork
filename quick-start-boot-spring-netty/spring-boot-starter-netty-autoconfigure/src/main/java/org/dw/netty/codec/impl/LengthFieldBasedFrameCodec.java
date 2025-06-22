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
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import lombok.extern.slf4j.Slf4j;

/**
 * 基于长度字段的帧编解码器
 * 使用 Netty 的 LengthFieldBasedFrameDecoder 和 LengthFieldPrepender
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LengthFieldBasedFrameCodec
 */
@Slf4j
@Component
public class LengthFieldBasedFrameCodec implements MessageDecoder, MessageEncoder {
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final LengthFieldBasedFrameDecoder frameDecoder;
    private final LengthFieldPrepender framePrepender;
    
    // 长度字段配置
    private static final int MAX_FRAME_LENGTH = 65535; // 最大帧长度
    private static final int LENGTH_FIELD_LENGTH = 4;  // 长度字段长度
    private static final int LENGTH_FIELD_OFFSET = 0;  // 长度字段偏移
    private static final int LENGTH_ADJUSTMENT = 0;    // 长度调整值
    private static final int INITIAL_BYTES_TO_STRIP = 4; // 跳过的字节数
    
    public LengthFieldBasedFrameCodec() {
        // 创建帧解码器
        this.frameDecoder = new LengthFieldBasedFrameDecoder(
            MAX_FRAME_LENGTH,
            LENGTH_FIELD_OFFSET,
            LENGTH_FIELD_LENGTH,
            LENGTH_ADJUSTMENT,
            INITIAL_BYTES_TO_STRIP
        );
        
        // 创建帧编码器
        this.framePrepender = new LengthFieldPrepender(LENGTH_FIELD_LENGTH);
    }
    
    @Override
    public String getCodecName() {
        return "LengthFieldBasedFrameCodec";
    }
    
    @Override
    public CodecType getCodecType() {
        return CodecType.CODEC;
    }
    
    @Override
    public int getPriority() {
        return 10; // 高优先级，用于帧处理
    }
    
    @Override
    public void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        if (!in.isReadable()) {
            return;
        }
        
        try {
            // 使用 Netty 的帧解码器处理
            List<Object> frameOut = new java.util.ArrayList<>();
            frameDecoder.decode(ctx, in, frameOut);
            
            // 处理解码后的帧
            for (Object frame : frameOut) {
                if (frame instanceof ByteBuf) {
                    ByteBuf frameBuf = (ByteBuf) frame;
                    try {
                        // 将 ByteBuf 转换为字节数组
                        byte[] frameBytes = new byte[frameBuf.readableBytes()];
                        frameBuf.readBytes(frameBytes);
                        
                        // 尝试解析为 JSON 消息
                        String jsonString = new String(frameBytes, StandardCharsets.UTF_8);
                        log.debug("解码帧消息: {}", jsonString);
                        
                        // 这里可以根据需要解析为具体的消息类型
                        // 暂时将 JSON 字符串作为消息内容
                        out.add(jsonString);
                        
                    } finally {
                        frameBuf.release();
                    }
                } else {
                    // 如果不是 ByteBuf，直接传递
                    out.add(frame);
                }
            }
            
        } catch (Exception e) {
            log.error("帧解码失败: {}", e.getMessage(), e);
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
            log.debug("编码帧消息: {}", jsonString);
            
            byte[] messageBytes = jsonString.getBytes(StandardCharsets.UTF_8);
            
            // 使用 Netty 的帧编码器处理
            ByteBuf messageBuf = Unpooled.wrappedBuffer(messageBytes);
            ByteBuf frameBuf = Unpooled.buffer();
            
            try {
                framePrepender.encode(ctx, messageBuf, frameBuf);
                
                // 将编码后的帧写入输出缓冲区
                out.writeBytes(frameBuf);
                
                log.debug("帧编码成功，数据长度: {}", frameBuf.readableBytes());
                
            } finally {
                messageBuf.release();
                frameBuf.release();
            }
            
        } catch (Exception e) {
            log.error("帧编码失败: {}", e.getMessage(), e);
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
     * 获取帧解码器配置信息
     */
    public String getFrameConfig() {
        return String.format(
            "LengthFieldBasedFrameCodec{maxFrameLength=%d, lengthFieldLength=%d, lengthFieldOffset=%d, lengthAdjustment=%d, initialBytesToStrip=%d}",
            MAX_FRAME_LENGTH, LENGTH_FIELD_LENGTH, LENGTH_FIELD_OFFSET, LENGTH_ADJUSTMENT, INITIAL_BYTES_TO_STRIP
        );
    }
} 