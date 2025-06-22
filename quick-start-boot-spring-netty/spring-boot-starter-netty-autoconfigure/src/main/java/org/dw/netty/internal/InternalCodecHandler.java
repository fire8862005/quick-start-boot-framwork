package org.dw.netty.internal;

import java.util.List;

import org.dw.netty.codec.CodecRegistry;
import org.dw.netty.codec.MessageDecoder;
import org.dw.netty.codec.MessageEncoder;
import org.dw.netty.message.Message;
import org.springframework.stereotype.Component;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import io.netty.handler.codec.MessageToByteEncoder;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

/**
 * 内部编解码器处理器，在Netty管道中处理编解码
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description InternalCodecHandler
 */
@Slf4j
@Component
public class InternalCodecHandler {
    
    @Resource
    private CodecRegistry codecRegistry;
    
    /**
     * 内部解码器
     */
    public class InternalDecoder extends ByteToMessageDecoder {
        
        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            if (!in.isReadable()) {
                return;
            }
            
            // 获取所有解码器
            List<MessageDecoder> decoders = codecRegistry.getDecoders();
            if (decoders.isEmpty()) {
                log.warn("未找到任何解码器，跳过解码");
                return;
            }
            
            // 尝试使用每个解码器进行解码
            boolean decoded = false;
            for (MessageDecoder decoder : decoders) {
                try {
                    int readerIndex = in.readerIndex();
                    decoder.decode(ctx, in, out);
                    
                    // 如果解码成功（有消息输出），则退出循环
                    if (!out.isEmpty()) {
                        log.debug("使用解码器 {} 成功解码 {} 条消息", decoder.getCodecName(), out.size());
                        decoded = true;
                        break;
                    }
                    
                    // 如果解码器没有消费任何字节，重置读取位置
                    if (in.readerIndex() == readerIndex) {
                        log.debug("解码器 {} 未消费任何字节", decoder.getCodecName());
                    }
                } catch (Exception e) {
                    log.error("解码器 {} 解码失败: {}", decoder.getCodecName(), e.getMessage(), e);
                    // 继续尝试下一个解码器
                }
            }
            
            // 如果所有解码器都失败，抛出解码异常
            if (!decoded && in.isReadable()) {
                log.warn("所有解码器都无法处理当前数据，剩余可读字节: {}", in.readableBytes());
                // 抛出解码异常，让 GlobalExceptionHandler 处理
                throw new DecoderException("所有解码器都无法处理当前数据");
            }
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            log.error("内部解码器异常: {}", cause.getMessage(), cause);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(cause);
        }
    }
    
    /**
     * 内部编码器
     */
    public class InternalEncoder extends MessageToByteEncoder<Message> {
        
        @Override
        protected void encode(ChannelHandlerContext ctx, Message msg, ByteBuf out) throws Exception {
            if (msg == null) {
                return;
            }
            
            // 获取所有编码器
            List<MessageEncoder> encoders = codecRegistry.getEncoders();
            if (encoders.isEmpty()) {
                log.warn("未找到任何编码器，跳过编码");
                throw new EncoderException("未找到任何编码器");
            }
            
            // 尝试使用每个编码器进行编码
            boolean encoded = false;
            for (MessageEncoder encoder : encoders) {
                try {
                    // 检查编码器是否支持该消息类型
                    if (!encoder.supportsEncode(msg.getClass())) {
                        continue;
                    }
                    
                    int writerIndex = out.writerIndex();
                    encoder.encode(ctx, msg, out);
                    
                    // 如果编码成功（有数据写入），则退出循环
                    if (out.writerIndex() > writerIndex) {
                        log.debug("使用编码器 {} 成功编码消息: {}", encoder.getCodecName(), msg.getClass().getSimpleName());
                        encoded = true;
                        break;
                    }
                } catch (Exception e) {
                    log.error("编码器 {} 编码失败: {}", encoder.getCodecName(), e.getMessage(), e);
                    // 继续尝试下一个编码器
                }
            }
            
            // 如果没有编码器成功编码，抛出编码异常
            if (!encoded) {
                log.warn("所有编码器都无法编码消息: {}", msg.getClass().getSimpleName());
                throw new EncoderException("所有编码器都无法编码消息: " + msg.getClass().getSimpleName());
            }
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            log.error("内部编码器异常: {}", cause.getMessage(), cause);
            // 将异常传播到 GlobalExceptionHandler 进行统一处理
            ctx.fireExceptionCaught(cause);
        }
        
        @Override
        protected boolean isPreferDirect() {
            return true;
        }
    }
    
    /**
     * 创建解码器实例
     * 
     * @return 解码器实例
     */
    public InternalDecoder createDecoder() {
        return new InternalDecoder();
    }
    
    /**
     * 创建编码器实例
     * 
     * @return 编码器实例
     */
    public InternalEncoder createEncoder() {
        return new InternalEncoder();
    }
} 