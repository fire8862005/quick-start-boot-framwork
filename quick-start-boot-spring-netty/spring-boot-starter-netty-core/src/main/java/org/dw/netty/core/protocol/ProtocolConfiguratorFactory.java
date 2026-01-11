package org.dw.netty.core.protocol;


import org.dw.netty.common.handle.in.GlobalExceptionHandler;
import org.dw.netty.common.handle.out.OutboundExceptionHandler;
import org.dw.netty.common.handle.out.OutboundLoggingHandler;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.MessageDispatcherHandler;
import org.dw.netty.core.handle.out.OutboundMessageInterceptorHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import lombok.extern.slf4j.Slf4j;

/**
 * 协议配置器工厂
 * <p>
 * 用于简化用户自定义协议配置器的创建过程。
 * 用户只需要实现 {@link ProtocolConfigurator} 接口，
 * 然后使用此工厂类创建完整的协议配置器。
 * <p>
 * 这样用户可以专注于业务相关的编解码器配置，
 * 而不必关心框架内部组件的注入。
 *
 * @author praying
 * @date 2024/07/25
 */
@Slf4j
@Component
public class ProtocolConfiguratorFactory {
    
    private final ProtocolConfiguratorRegistry configuratorRegistry;
    private final MessageDispatcherHandler dispatcherHandler;
    private final GlobalExceptionHandler globalExceptionHandler;
    private final OutboundLoggingHandler outboundLoggingHandler;
    private final OutboundExceptionHandler outboundExceptionHandler;
    private final OutboundMessageInterceptorHandler outboundMessageInterceptorHandler;
    
    /**
     * 构造函数
     */
    public ProtocolConfiguratorFactory(
            ProtocolConfiguratorRegistry configuratorRegistry,
            MessageDispatcherHandler dispatcherHandler,
            GlobalExceptionHandler globalExceptionHandler,
            OutboundLoggingHandler outboundLoggingHandler,
            @Autowired(required = false) DuplexMetricsHandler outboundMetricsHandler,
            OutboundExceptionHandler outboundExceptionHandler,
            @Autowired(required = false) OutboundMessageInterceptorHandler outboundMessageInterceptorHandler) {
        this.configuratorRegistry = configuratorRegistry;
        this.dispatcherHandler = dispatcherHandler;
        this.globalExceptionHandler = globalExceptionHandler;
        this.outboundLoggingHandler = outboundLoggingHandler;
        this.outboundExceptionHandler = outboundExceptionHandler;
        this.outboundMessageInterceptorHandler = outboundMessageInterceptorHandler;
    }
    
    /**
     * 创建协议配置器
     * <p>
     * 用户提供简化的协议配置器实现，工厂负责创建完整的配置器。
     * 创建的配置器会自动注册到配置器注册中心。
     * 
     * @param configurator 用户实现的简化协议配置器
     * @return 完整的协议配置器
     */
    public ProtocolPipelineConfigurator create(ProtocolConfigurator configurator) {
        DelegatingProtocolPipelineConfigurator delegatingConfigurator =
                new DelegatingProtocolPipelineConfigurator(
                        configurator,
                        dispatcherHandler,
                        globalExceptionHandler,
                        outboundLoggingHandler,
                        outboundExceptionHandler,
                        outboundMessageInterceptorHandler);
        
        // 直接注册配置器
        registerConfigurator(configurator.getProtocolName(), delegatingConfigurator);
        
        return delegatingConfigurator;
    }
    
    /**
     * 将配置器注册到注册中心
     * 
     * @param protocolName 协议名称
     * @param configurator 协议配置器
     */
    private void registerConfigurator(String protocolName, ProtocolPipelineConfigurator configurator) {
        try {
            configuratorRegistry.registerConfigurator(protocolName, configurator);
        } catch (Exception e) {
            log.warn("无法注册配置器到注册中心: {}", e.getMessage());
        }
    }
    
    /**
     * 用户简化的协议配置器接口
     * <p>
     * 用户只需要实现这个接口，专注于业务相关的编解码器配置。
     */
    public interface ProtocolConfigurator {
        
        /**
         * 获取协议名称
         * 
         * @return 协议名称
         */
        String getProtocolName();
        
        /**
         * 配置入站处理器
         * <p>
         * 添加协议特定的入站处理器，如解码器等。
         * 
         * @param pipeline 通道管道
         * @param helper 处理器添加助手
         */
        void configureInboundHandlers(ChannelPipeline pipeline, HandlerHelper helper);
        
        /**
         * 配置出站处理器
         * <p>
         * 添加协议特定的出站处理器，如编码器等。
         * 
         * @param pipeline 通道管道
         * @param helper 处理器添加助手
         */
        void configureOutboundHandlers(ChannelPipeline pipeline, HandlerHelper helper);
    }
    
    /**
     * 处理器添加助手
     * <p>
     * 用于简化添加处理器的过程，提供日志记录等功能。
     */
    public interface HandlerHelper {
        
        /**
         * 添加处理器
         * 
         * @param pipeline 通道管道
         * @param name 处理器名称
         * @param handler 处理器实例
         */
        void addHandler(ChannelPipeline pipeline, String name, ChannelHandler handler);
    }
    
    /**
     * 委托协议配置器
     * <p>
     * 将用户的简化配置器与框架组件结合，创建完整的协议配置器。
     */
    public static class DelegatingProtocolPipelineConfigurator extends AbstractProtocolPipelineConfigurator {
        
        private final ProtocolConfigurator delegate;
        private final HandlerHelper helper;
        
        public DelegatingProtocolPipelineConfigurator(
                ProtocolConfigurator delegate,
                MessageDispatcherHandler dispatcherHandler,
                GlobalExceptionHandler globalExceptionHandler,
                OutboundLoggingHandler outboundLoggingHandler,
                OutboundExceptionHandler outboundExceptionHandler,
                OutboundMessageInterceptorHandler outboundMessageInterceptorHandler) {
            super(dispatcherHandler, globalExceptionHandler, outboundLoggingHandler,
                    outboundExceptionHandler,outboundMessageInterceptorHandler);
            this.delegate = delegate;
            this.helper = this::addHandler;
        }
        
        /**
         * 获取委托的配置器
         * 
         * @return 委托的配置器
         */
        public ProtocolConfigurator getDelegate() {
            return delegate;
        }
        
        @Override
        public String getProtocolName() {
            return delegate.getProtocolName();
        }
        
        @Override
        protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline) {
            delegate.configureInboundHandlers(pipeline, helper);
        }
        
        @Override
        protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline) {
            delegate.configureOutboundHandlers(pipeline, helper);
        }
    }
} 