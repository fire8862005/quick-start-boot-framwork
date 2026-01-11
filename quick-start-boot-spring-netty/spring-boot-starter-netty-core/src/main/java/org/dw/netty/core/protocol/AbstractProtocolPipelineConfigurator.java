package org.dw.netty.core.protocol;

import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.common.support.PipelineUtil;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import lombok.extern.slf4j.Slf4j;


/**
 * 协议管道配置器抽象基类
 * <p>
 * 为所有 ProtocolPipelineConfigurator 实现类提供通用的逻辑和辅助方法。
 * 实现了模板方法模式，定义了配置管道的基本骨架，让具体子类实现特定的配置步骤。
 * <p>
 * 这个抽象类确保了所有协议配置器遵循一致的配置流程和命名约定，
 * 提高了代码的可维护性和一致性。
 *
 * @author praying
 * @date 2024/06/25
 */
@Slf4j
public abstract class AbstractProtocolPipelineConfigurator implements ProtocolPipelineConfigurator {

    // 公共处理器
    protected final MessageDispatcherHandler dispatcherHandler;
    protected final GlobalExceptionHandler globalExceptionHandler;
    protected final OutboundLoggingHandler outboundLoggingHandler;
    protected final OutboundExceptionHandler outboundExceptionHandler;
    protected final OutboundMessageInterceptorHandler outboundMessageInterceptorHandler;

    /**
     * 构造函数
     * 
     * @param dispatcherHandler 消息分发处理器
     * @param globalExceptionHandler 全局异常处理器
     * @param outboundLoggingHandler 出站日志处理器
     * @param outboundExceptionHandler 出站异常处理器
     */
    protected AbstractProtocolPipelineConfigurator(
            MessageDispatcherHandler dispatcherHandler,
            GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler,
            OutboundExceptionHandler outboundExceptionHandler, OutboundMessageInterceptorHandler outboundMessageInterceptorHandler) {
        
        this.dispatcherHandler = dispatcherHandler;
        this.globalExceptionHandler = globalExceptionHandler;
        this.outboundLoggingHandler = outboundLoggingHandler;
        this.outboundExceptionHandler = outboundExceptionHandler;
        this.outboundMessageInterceptorHandler = outboundMessageInterceptorHandler;
    }

    @Override
    public void configure(SocketChannel ch) {
        ChannelPipeline pipeline = ch.pipeline();
        
        String protocolName = getProtocolName();
        log.debug("配置{}协议管道开始...", protocolName);
        
        // 按顺序配置处理器
        configureInboundHandlers(pipeline);
        configureOutboundHandlers(pipeline);
        
        log.debug("{}协议管道配置完成", protocolName);
    }
    
    /**
     * 配置入站处理器
     * <p>
     * 负责添加所有与入站消息处理相关的ChannelHandler，
     * 包括分帧器、解码器、业务处理器等。
     * 
     * @param pipeline 要配置的通道管道
     */
    protected void configureInboundHandlers(ChannelPipeline pipeline) {
        log.debug("添加入站处理器开始...");
        
        // 添加协议特定的入站处理器
        addProtocolSpecificInboundHandlers(pipeline);
        
        // 添加公共入站处理器
        addHandler(pipeline,"dispatcherHandler", dispatcherHandler);
        addHandler(pipeline,"globalExceptionHandler", globalExceptionHandler);
    }
    
    /**
     * 配置出站处理器
     * <p>
     * 负责添加所有与出站消息处理相关的ChannelHandler，
     * 包括日志记录器、指标收集器、异常处理器和编码器等。
     * 
     * @param pipeline 要配置的通道管道
     */
    protected void configureOutboundHandlers(ChannelPipeline pipeline) {
        log.debug("添加出站处理器开始...");

        // 添加公共出站处理器
        addHandler(pipeline,"outboundExceptionHandler", outboundExceptionHandler);
        addHandler(pipeline,"outboundLoggingHandler", outboundLoggingHandler);
        // 添加协议特定的出站处理器
        addProtocolSpecificOutboundHandlers(pipeline);
        // 添加出站消息拦截器处理器（如果存在）
        if (outboundMessageInterceptorHandler != null) {
            addHandler(pipeline,"outboundMessageInterceptorHandler", outboundMessageInterceptorHandler);
        }

    }
    
    /**
     * 添加协议特定的入站处理器
     * <p>
     * 该方法需要被子类实现，添加特定于协议的入站处理器，
     * 如帧解码器和消息解码器等。
     * 
     * @param pipeline 要配置的通道管道
     */
    protected abstract void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline);
    
    /**
     * 添加协议特定的出站处理器
     * <p>
     * 该方法需要被子类实现，添加特定于协议的出站处理器，
     * 如消息编码器和帧编码器等。
     * 
     * @param pipeline 要配置的通道管道
     */
    protected abstract void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline);
    
    /**
     * 添加具有名称的处理器
     * <p>
     * 辅助方法，用于将处理器添加到管道中，并使用统一的命名约定。
     * 
     * @param pipeline 要配置的通道管道
     * @param name 处理器名称
     * @param handler 处理器实例
     */
    protected void addHandler(ChannelPipeline pipeline, String name, ChannelHandler handler) {
        PipelineUtil.addHandler(pipeline, name, handler);
    }
} 