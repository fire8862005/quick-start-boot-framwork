package org.dw.netty.actuator.health;


import org.dw.netty.core.management.DistributedConnectionManager;
import org.dw.netty.core.server.NettyServer;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty服务器健康指示器
 * <p>
 * 为Spring Boot Actuator提供Netty服务器的健康状态信息。
 * 通过/actuator/health端点暴露服务状态，可用于外部监控系统。
 *
 * @author praying
 * @date 2024/07/20
 */
@Slf4j
@RequiredArgsConstructor
public class NettyServerHealthIndicator implements HealthIndicator {

    private final NettyServer nettyServer;
    private final DistributedConnectionManager connectionManager;

    @Override
    public Health health() {
        try {
            if (nettyServer.isRunning()) {
                // 服务器正常运行
                return Health.up()
                        .withDetail("status", "running")
                        .withDetail("connections", connectionManager.getAllConnectionIdsCount())
                        .withDetail("port", nettyServer.getPort())
                        .withDetail("host", nettyServer.getHost())
                        .withDetail("startTime", nettyServer.getStartTime())
                        .withDetail("uptime", (System.currentTimeMillis() - nettyServer.getStartTime()) / 1000 + "s")
                        .build();
            } else {
                // 服务器已停止
                return Health.down()
                        .withDetail("status", "stopped")
                        .withDetail("reason", "Netty server is not running")
                        .build();
            }
        } catch (Exception e) {
            log.error("获取Netty服务器健康状态时出错", e);
            return Health.down()
                    .withDetail("status", "error")
                    .withDetail("error", e.getMessage())
                    .build();
        }
    }
} 