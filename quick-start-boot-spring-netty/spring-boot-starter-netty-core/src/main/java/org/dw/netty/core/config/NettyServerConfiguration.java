package org.dw.netty.core.config;

import org.dw.netty.common.handle.ThrottleHandler;
import org.dw.netty.common.handle.in.HealthCheckHandler;
import org.dw.netty.common.handle.in.IdleStateEventHandler;
import org.dw.netty.common.handle.in.InboundLoggingHandler;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.channel.NettyServerChannelInitializer;
import org.dw.netty.core.handle.DuplexMetricsHandler;
import org.dw.netty.core.handle.in.SimpleConnectionIdHandler;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.ProtocolDetectionHandlerFactory;
import org.dw.netty.core.server.NettyServer;
import org.dw.netty.core.transport.TransportChannelConfigurator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollServerSocketChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.ServerSocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import io.netty.util.concurrent.EventExecutorGroup;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty服务器自动配置类
 * <p>
 * 负责配置Netty服务器相关的Bean，包括ServerBootstrap、线程组和服务器实例。
 *
 * @author praying
 * @date 2024/07/15
 */
@Slf4j
@Configuration
public class NettyServerConfiguration {

    /**
     * 创建Netty服务器通道初始化器
     */
    @Bean
    @ConditionalOnMissingBean
    public TransportChannelConfigurator transportChannelConfigurator(
            NettyProperties nettyProperties,
            @Autowired(required = false) SslContext sslContext,
            SimpleConnectionIdHandler connectionIdHandler,
            @Autowired(required = false) InboundLoggingHandler inboundLoggingHandler,
            @Autowired(required = false) DuplexMetricsHandler duplexMetricsHandler,
            @Autowired(required = false) HealthCheckHandler healthCheckHandler,
            @Autowired(required = false) ThrottleHandler throttleHandler,
            IdleStateEventHandler idleStateEventHandler) {
        return new TransportChannelConfigurator(
                nettyProperties,
                sslContext,
                connectionIdHandler,
                inboundLoggingHandler,
                duplexMetricsHandler,
                healthCheckHandler,
                throttleHandler,
                idleStateEventHandler);
    }

    @Bean
    @ConditionalOnMissingBean
    public NettyServerChannelInitializer channelInitializer(
            @Autowired(required = false) ProtocolDetectionHandlerFactory protocolDetectionHandlerFactory,
            ProtocolConfiguratorRegistry protocolConfiguratorRegistry,
            NettyProperties nettyProperties,
            TransportChannelConfigurator transportChannelConfigurator) {

        return new NettyServerChannelInitializer(
                protocolDetectionHandlerFactory,
                protocolConfiguratorRegistry,
                nettyProperties,
                transportChannelConfigurator);
    }

    /**
     * 创建Netty服务器引导对象
     */
    @Bean
    @ConditionalOnMissingBean
    public ServerBootstrap serverBootstrap(
            NettyProperties nettyProperties,
            @Qualifier("bossGroup") EventLoopGroup bossGroup,
            @Qualifier("workerGroup") EventLoopGroup workerGroup,
            NettyServerChannelInitializer channelInitializer) {
        
        // 简化配置，集中在一处
        return new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(getServerSocketChannelClass(nettyProperties))
                .childHandler(channelInitializer)
                .option(ChannelOption.SO_BACKLOG, nettyProperties.getServer().getSoBacklog())
                .childOption(ChannelOption.SO_KEEPALIVE, nettyProperties.getServer().isSoKeepalive())
                .childOption(ChannelOption.TCP_NODELAY, nettyProperties.getServer().isTcpNodelay());
    }
    
    /**
     * 创建Netty服务器实例
     */
    @Bean
    @ConditionalOnMissingBean
    public NettyServer nettyServer(
            ServerBootstrap bootstrap,
            NettyProperties nettyProperties,
            @Qualifier("bossGroup") EventLoopGroup bossGroup,
            @Qualifier("workerGroup") EventLoopGroup workerGroup) {
        return new NettyServer(nettyProperties, bootstrap, bossGroup, workerGroup);
    }
    
    /**
     * 创建业务线程组
     */
    @Bean(name = "businessGroup", destroyMethod = "shutdownGracefully")
    @ConditionalOnMissingBean(name = "businessGroup")
    public EventExecutorGroup businessGroup(NettyProperties nettyProperties) {
        int threads = nettyProperties.getBusinessThreads();
        if (threads <= 0) {
            threads = Runtime.getRuntime().availableProcessors() * 2;
        }
        return new DefaultEventExecutorGroup(threads);
    }
    
    /**
     * 创建boss线程组
     */
    @Bean(name = "bossGroup", destroyMethod = "shutdownGracefully")
    @ConditionalOnMissingBean(name = "bossGroup")
    public EventLoopGroup bossGroup(NettyProperties nettyProperties) {
        int threads = nettyProperties.getServer().getBossThreads();
        return createEventLoopGroup(threads, nettyProperties.getServer().isEpollEnabled());
    }
    
    /**
     * 创建worker线程组
     */
    @Bean(name = "workerGroup", destroyMethod = "shutdownGracefully")
    @ConditionalOnMissingBean(name = "workerGroup")
    public EventLoopGroup workerGroup(NettyProperties nettyProperties) {
        int threads = nettyProperties.getServer().getWorkerThreads();
        if (threads <= 0) {
            threads = Runtime.getRuntime().availableProcessors() * 2;
        }
        return createEventLoopGroup(threads, nettyProperties.getServer().isEpollEnabled());
    }
    
    /**
     * 创建事件循环组，根据环境选择适当的实现
     */
    private EventLoopGroup createEventLoopGroup(int threads, boolean epollEnabled) {
        boolean useEpoll = Epoll.isAvailable() && epollEnabled;
        return useEpoll ? new EpollEventLoopGroup(threads) : new NioEventLoopGroup(threads);
    }
    
    /**
     * 获取服务器Socket通道类
     */
    private Class<? extends ServerSocketChannel> getServerSocketChannelClass(NettyProperties nettyProperties) {
        boolean useEpoll = Epoll.isAvailable() && nettyProperties.getServer().isEpollEnabled();
        return useEpoll ? EpollServerSocketChannel.class : NioServerSocketChannel.class;
    }
} 