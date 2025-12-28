package org.dw.netty.core.protocol;

import java.util.List;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.protocol.CompositeProtocolDetectionStrategy;
import org.dw.netty.common.protocol.ProtocolDetectionStrategy;
import org.dw.netty.common.support.PipelineUtil;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.ByteToMessageDecoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 协议检测处理器
 * <p>
 * 该处理器用于在数据接收时进行协议检测。它会暂存初始数据，直到收集到足够的数据或超时，
 * 然后使用配置的协议检测策略确定使用哪种协议，最后相应地配置通道管道。
 * <p>
 * 这种方法比在连接建立时立即检测协议更可靠，因为它确保有足够的数据用于检测。
 * 
 * @author praying
 * @date 2024/07/15
 */
@Slf4j
public class ProtocolDetectionDispatcher extends ByteToMessageDecoder {
    
    private final Object protocolDetector;
    private final ProtocolConfiguratorRegistry configuratorRegistry;
    private final int maxDetectionBytes;
    private final String defaultProtocol;
    
    /**
     * 构造函数 - 使用ProtocolDetectionStrategy
     * 
     * @param protocolDetectionStrategy 协议检测策略
     * @param configuratorRegistry 协议配置器注册中心
     * @param maxDetectionBytes 最大检测字节数
     * @param defaultProtocol 默认协议
     */
    public ProtocolDetectionDispatcher(
            ProtocolDetectionStrategy protocolDetectionStrategy,
            ProtocolConfiguratorRegistry configuratorRegistry,
            int maxDetectionBytes,
            String defaultProtocol) {
        this.protocolDetector = protocolDetectionStrategy;
        this.configuratorRegistry = configuratorRegistry;
        this.maxDetectionBytes = maxDetectionBytes;
        this.defaultProtocol = defaultProtocol;
    }
    
    /**
     * 构造函数 - 使用CompositeProtocolDetectionStrategy
     * 
     * @param compositeProtocolDetectionStrategy 组合协议检测策略
     * @param configuratorRegistry 协议配置器注册中心
     * @param maxDetectionBytes 最大检测字节数
     * @param defaultProtocol 默认协议
     */
    public ProtocolDetectionDispatcher(
            CompositeProtocolDetectionStrategy compositeProtocolDetectionStrategy,
            ProtocolConfiguratorRegistry configuratorRegistry,
            int maxDetectionBytes,
            String defaultProtocol) {
        this.protocolDetector = compositeProtocolDetectionStrategy;
        this.configuratorRegistry = configuratorRegistry;
        this.maxDetectionBytes = maxDetectionBytes;
        this.defaultProtocol = defaultProtocol;
    }
    
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        // 如果数据不足，等待更多数据
        if (in.readableBytes() < 1) {
            return;
        }
        
        // 保存读取位置，以便稍后恢复
        in.markReaderIndex();
        
        // 将通道转换为SocketChannel
        SocketChannel channel = (SocketChannel) ctx.channel();
        
        // 存储缓冲区数据，供检测策略使用
        channel.attr(ChannelAttributes.BUFFERED_DATA).set(in.duplicate());
        
        // 检测协议
        String protocol = detectProtocol(channel);
        
        // 恢复读取位置
        in.resetReaderIndex();
        
        // 如果检测到协议，配置管道
        if (protocol != null) {
            configureChannel(ctx, protocol);
            // 将当前缓冲区中的数据重新送入pipeline进行处理
            ctx.pipeline().fireChannelRead(in.retain());
        } else if (in.readableBytes() >= maxDetectionBytes) {
            // 如果已经读取了足够的数据但仍无法检测协议，使用默认协议
            log.warn("无法检测协议，使用默认协议: {}", defaultProtocol);
            configureChannel(ctx, defaultProtocol);
            // 将当前缓冲区中的数据重新送入pipeline进行处理
            ctx.pipeline().fireChannelRead(in.retain());
        }
        // 否则继续等待更多数据
    }
    
    /**
     * 检测协议
     */
    private String detectProtocol(SocketChannel channel) {
        try {
            if (protocolDetector instanceof ProtocolDetectionStrategy) {
                return ((ProtocolDetectionStrategy) protocolDetector).detectProtocol(channel);
            } else if (protocolDetector instanceof CompositeProtocolDetectionStrategy) {
                return ((CompositeProtocolDetectionStrategy) protocolDetector).detectProtocol(channel);
            }
            return null;
        } catch (Exception e) {
            log.error("协议检测失败: {}", e.getMessage());
            return null;
        }
    }
    
    /**
     * 配置通道
     */
    private void configureChannel(ChannelHandlerContext ctx, String protocol) {
        ChannelPipeline pipeline = ctx.pipeline();
        
        // 获取协议配置器
        ProtocolPipelineConfigurator configurator =
                configuratorRegistry.getConfigurator(protocol);
        
        if (configurator == null) {
            log.error("未找到协议配置器: {}", protocol);
            ctx.close();
            return;
        }
        
        try {
            // 移除此处理器
            PipelineUtil.removeHandler(pipeline, this);
            // 配置管道
            configurator.configure((SocketChannel) ctx.channel());
            //打印最终 pipeline
            log.info("【协议配置完成】协议={}, 连接={}, Pipeline处理器顺序: {}",
                    protocol,
                    ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get(),
                    ctx.pipeline().names()
            );
        } catch (Exception e) {
            log.error("配置协议失败: {}", e.getMessage());
            ctx.close();
        }
    }
} 