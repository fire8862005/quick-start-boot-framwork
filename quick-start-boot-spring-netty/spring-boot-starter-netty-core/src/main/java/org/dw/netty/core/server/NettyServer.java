package org.dw.netty.core.server;

import java.net.InetSocketAddress;

import org.dw.netty.common.support.NettyProperties;
import org.springframework.context.SmartLifecycle;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.EventLoopGroup;
import io.netty.util.concurrent.Future;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty服务器
 * <p>
 * 负责 Netty 服务端的启动、停止和运行状态查询。
 * 通过实现 {@link SmartLifecycle}，把 Netty 的生命周期纳入 Spring 容器统一管理。
 */
@Slf4j
@RequiredArgsConstructor
public class NettyServer implements SmartLifecycle {

    private final NettyProperties nettyProperties;
    private final ServerBootstrap serverBootstrap;
    private final EventLoopGroup bossGroup;
    private final EventLoopGroup workerGroup;

    /**
     * 服务器绑定端口后的通道
     */
    private Channel serverChannel;
    
    /**
     * 服务器是否正在运行
     */
    private boolean running = false;
    
    /**
     * 服务器启动时间（毫秒）
     */
    private long startTime;

    /**
     * 启动Netty服务器
     */
    @Override
    public void start() {
        if (isRunning()) {
            log.info("Netty服务器已经在运行中");
            return;
        }

        try {
            // 启动时只在这里真正 bind 端口，前面的自动配置阶段都只是在准备运行所需 Bean。
            InetSocketAddress address = new InetSocketAddress(
                    nettyProperties.getServer().getHost(),
                    nettyProperties.getServer().getPort());
            serverChannel = serverBootstrap.bind(address).sync().channel();
            running = true;
            startTime = System.currentTimeMillis();
            
            log.info("Netty服务器已启动，监听: {}:{}", 
                    nettyProperties.getServer().getHost(),
                    nettyProperties.getServer().getPort());
            
            // 关闭回调只做状态观测，不在这里触发二次 shutdown，避免和 stop() 重复。
            serverChannel.closeFuture().addListener((Future<Void> future) -> {
                log.info("Netty服务器通道已关闭: {}", future.isSuccess() ? "成功" : "失败");
            });
            
        } catch (Exception e) {
            running = false;
            log.error("Netty服务器启动失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 停止Netty服务器
     */
    @Override
    public void stop() {
        if (!isRunning()) {
            return;
        }

        log.info("正在关闭Netty服务器...");
        
        try {
            // 先关监听通道，再优雅关闭事件循环组，避免新连接继续进入。
            if (serverChannel != null) {
                serverChannel.close().sync();
                serverChannel = null;
            }
            
            // 优雅关闭事件循环组
            Future<?> bossFuture = bossGroup.shutdownGracefully();
            Future<?> workerFuture = workerGroup.shutdownGracefully();
            
            bossFuture.sync();
            workerFuture.sync();
            
            log.info("Netty服务器已关闭");
            
        } catch (Exception e) {
            log.error("关闭Netty服务器时出错: {}", e.getMessage(), e);
        } finally {
            running = false;
        }
    }

    /**
     * 获取服务器运行状态
     */
    @Override
    public boolean isRunning() {
        return running;
    }
    
    /**
     * 在所有其他Spring Bean初始化后启动
     */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    /**
     * 是否自动启动
     */
    @Override
    public boolean isAutoStartup() {
        return true;
    }

    /**
     * 停止服务器并执行回调
     */
    @Override
    public void stop(Runnable callback) {
        stop();
        callback.run();
    }
    
    /**
     * 获取服务器监听端口
     * 
     * @return 端口号
     */
    public int getPort() {
        if (serverChannel != null && serverChannel.localAddress() instanceof InetSocketAddress address) {
            return address.getPort();
        }
        return nettyProperties.getServer().getPort();
    }
    
    /**
     * 获取服务器绑定的主机地址
     * 
     * @return 主机地址
     */
    public String getHost() {
        if (serverChannel != null && serverChannel.localAddress() instanceof InetSocketAddress address) {
            return address.getHostString();
        }
        return nettyProperties.getServer().getHost();
    }
    
    /**
     * 获取服务器启动时间
     * 
     * @return 启动时间（毫秒）
     */
    public long getStartTime() {
        return startTime;
    }
    
    /**
     * 获取服务器运行时长（毫秒）
     * 
     * @return 运行时长
     */
    public long getUptime() {
        if (!isRunning()) {
            return 0;
        }
        return System.currentTimeMillis() - startTime;
    }
} 
