package org.dw.netty.channel;

import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLEngine;

import org.dw.netty.config.NettyProperties;
import org.dw.netty.handler.ConnectionHandler;
import org.dw.netty.handler.GlobalExceptionHandler;
import org.dw.netty.handler.HeartbeatHandler;
import org.dw.netty.internal.InternalCodecHandler;
import org.dw.netty.internal.InternalMessageDispatcherHandler;
import org.dw.netty.metrics.MetricsHandler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslHandler;
import io.netty.handler.timeout.IdleStateHandler;

/**
 * @author praying
 * @date 2024/3/17 21:23
 * @description NettyServerChannelInitializer
 */
@Component
public class NettyServerChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final NettyProperties nettyProperties;
    private final HeartbeatHandler heartbeatHandler;
    private final ConnectionHandler connectionHandler;
    private final MetricsHandler metricsHandler;
    private final InternalMessageDispatcherHandler internalMessageDispatcherHandler;
    private final InternalCodecHandler internalCodecHandler;
    private final GlobalExceptionHandler globalExceptionHandler;
    private final ObjectProvider<SslContext> sslContextProvider;

    public NettyServerChannelInitializer(NettyProperties nettyProperties, 
                                       HeartbeatHandler heartbeatHandler, 
                                       ConnectionHandler connectionHandler, 
                                       MetricsHandler metricsHandler, 
                                       InternalMessageDispatcherHandler internalMessageDispatcherHandler,
                                       InternalCodecHandler internalCodecHandler,
                                       GlobalExceptionHandler globalExceptionHandler, 
                                       ObjectProvider<SslContext> sslContextProvider) {
        this.nettyProperties = nettyProperties;
        this.heartbeatHandler = heartbeatHandler;
        this.connectionHandler = connectionHandler;
        this.metricsHandler = metricsHandler;
        this.internalMessageDispatcherHandler = internalMessageDispatcherHandler;
        this.internalCodecHandler = internalCodecHandler;
        this.globalExceptionHandler = globalExceptionHandler;
        this.sslContextProvider = sslContextProvider;
    }

    @Override
    protected void initChannel(SocketChannel ch) throws Exception {
        // Add SSL handler if TLS is enabled
        sslContextProvider.ifAvailable(sslContext -> {
            SSLEngine sslEngine = sslContext.newEngine(ch.alloc());
            ch.pipeline().addLast("sslHandler", new SslHandler(sslEngine));
        });

        ch.pipeline()
                .addLast(connectionHandler)
                .addLast(metricsHandler)
                .addLast(new IdleStateHandler(nettyProperties.getReaderIdleTime(),
                        nettyProperties.getWriterIdleTime(),
                        nettyProperties.getAllIdleTime(),
                        TimeUnit.SECONDS))
                .addLast(heartbeatHandler)
                // 添加编解码器处理器
                .addLast("decoder", internalCodecHandler.createDecoder())
                .addLast("encoder", internalCodecHandler.createEncoder())
                .addLast(internalMessageDispatcherHandler)
                .addLast(globalExceptionHandler);
    }
} 