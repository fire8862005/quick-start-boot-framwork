package org.dw.netty.server;

import java.net.InetSocketAddress;

import org.dw.netty.channel.NettyServerChannelInitializer;
import org.dw.netty.config.NettyProperties;
import org.springframework.stereotype.Component;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * @author praying
 * @date 2024/3/17 21:13
 * @description NettyServer
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NettyServer {
    private final NettyProperties nettyProperties;
    private final NettyServerChannelInitializer nettyServerChannelInitializer;
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel channel;

    public void start() throws InterruptedException {
        bossGroup = new NioEventLoopGroup(nettyProperties.getBossThreads());
        workerGroup = new NioEventLoopGroup(nettyProperties.getWorkerThreads());
        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .localAddress(new InetSocketAddress(nettyProperties.getHost(), nettyProperties.getPort()))
                .childHandler(nettyServerChannelInitializer);
        ChannelFuture future = bootstrap.bind().sync();
        if (future.isSuccess()) {
            channel = future.channel();
            log.info("Netty server started on port: {}", nettyProperties.getPort());
        } else {
            log.error("Netty server start failed.");
            throw new RuntimeException("Netty server start failed.");
        }
    }

    @PreDestroy
    public void stop() {
        if (channel != null) {
            channel.close();
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        log.info("Netty server stopped.");
    }
} 