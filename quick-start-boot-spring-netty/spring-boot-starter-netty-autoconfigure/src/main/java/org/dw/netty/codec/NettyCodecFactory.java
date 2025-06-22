package org.dw.netty.codec;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.dw.netty.message.Message;
import org.springframework.stereotype.Component;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty 编解码器工厂类
 * 提供常用的 Netty 编解码器创建方法
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description NettyCodecFactory
 */
@Slf4j
@Component
public class NettyCodecFactory {
    
    /**
     * 创建基于长度字段的帧编解码器
     * 
     * @param maxFrameLength 最大帧长度
     * @param lengthFieldLength 长度字段长度
     * @param lengthFieldOffset 长度字段偏移
     * @param lengthAdjustment 长度调整值
     * @param initialBytesToStrip 跳过的字节数
     * @return 编解码器
     */
    public static MessageCodec createLengthFieldBasedFrameCodec(
            int maxFrameLength,
            int lengthFieldLength,
            int lengthFieldOffset,
            int lengthAdjustment,
            int initialBytesToStrip) {
        
        return new MessageCodec() {
            private final LengthFieldBasedFrameDecoder frameDecoder = new LengthFieldBasedFrameDecoder(
                maxFrameLength, lengthFieldOffset, lengthFieldLength, lengthAdjustment, initialBytesToStrip
            );
            private final LengthFieldPrepender framePrepender = new LengthFieldPrepender(lengthFieldLength);
            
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
                return 10;
            }
        };
    }
    
    /**
     * 创建基于分隔符的帧编解码器
     * 
     * @param maxFrameLength 最大帧长度
     * @param delimiter 分隔符
     * @param charset 字符集
     * @return 编解码器
     */
    public static MessageCodec createDelimiterBasedFrameCodec(
            int maxFrameLength,
            String delimiter,
            Charset charset) {
        
        return new MessageCodec() {
            private final ByteBuf delimiterBuf = Unpooled.copiedBuffer(delimiter, charset);
            private final DelimiterBasedFrameDecoder frameDecoder = new DelimiterBasedFrameDecoder(
                maxFrameLength, delimiterBuf
            );
            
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
                return 20;
            }
        };
    }
    
    /**
     * 创建字符串编解码器
     * 
     * @param charset 字符集
     * @return 编解码器
     */
    public static MessageCodec createStringCodec(Charset charset) {
        return new MessageCodec() {
            private final StringDecoder stringDecoder = new StringDecoder(charset);
            private final StringEncoder stringEncoder = new StringEncoder(charset);
            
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
                return 50;
            }
        };
    }
    
    /**
     * 创建默认的基于长度字段的帧编解码器
     * 
     * @return 编解码器
     */
    public static MessageCodec createDefaultLengthFieldBasedFrameCodec() {
        return createLengthFieldBasedFrameCodec(65535, 4, 0, 0, 4);
    }
    
    /**
     * 创建默认的基于换行符的帧编解码器
     * 
     * @return 编解码器
     */
    public static MessageCodec createDefaultDelimiterBasedFrameCodec() {
        return createDelimiterBasedFrameCodec(65535, "\n", StandardCharsets.UTF_8);
    }
    
    /**
     * 创建默认的字符串编解码器
     * 
     * @return 编解码器
     */
    public static MessageCodec createDefaultStringCodec() {
        return createStringCodec(StandardCharsets.UTF_8);
    }
    
    /**
     * 创建自定义编解码器
     * 
     * @param name 编解码器名称
     * @param priority 优先级
     * @param decoder 解码器实现
     * @param encoder 编码器实现
     * @return 编解码器
     */
    public static MessageCodec createCustomCodec(
            String name,
            int priority,
            CustomDecoder decoder,
            CustomEncoder encoder) {
        
        return new MessageCodec() {
            @Override
            public String getCodecName() {
                return name;
            }
            
            @Override
            public CodecType getCodecType() {
                return CodecType.CODEC;
            }
            
            @Override
            public int getPriority() {
                return priority;
            }
        };
    }
    
    /**
     * 自定义解码器接口
     */
    @FunctionalInterface
    public interface CustomDecoder {
        void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception;
    }
    
    /**
     * 自定义编码器接口
     */
    @FunctionalInterface
    public interface CustomEncoder {
        void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception;
    }
    
    /**
     * 获取所有可用的编解码器类型
     */
    public static String[] getAvailableCodecTypes() {
        return new String[]{
            "LengthFieldBasedFrameCodec",
            "DelimiterBasedFrameCodec", 
            "StringCodec",
            "CustomCodec"
        };
    }
    
    /**
     * 获取编解码器配置示例
     */
    public static String getCodecConfigExample() {
        return """
            # 基于长度字段的帧编解码器配置示例
            LengthFieldBasedFrameCodec:
              maxFrameLength: 65535
              lengthFieldLength: 4
              lengthFieldOffset: 0
              lengthAdjustment: 0
              initialBytesToStrip: 4
            
            # 基于分隔符的帧编解码器配置示例
            DelimiterBasedFrameCodec:
              maxFrameLength: 65535
              delimiter: "\\n"
              charset: "UTF-8"
            
            # 字符串编解码器配置示例
            StringCodec:
              charset: "UTF-8"
            """;
    }
} 