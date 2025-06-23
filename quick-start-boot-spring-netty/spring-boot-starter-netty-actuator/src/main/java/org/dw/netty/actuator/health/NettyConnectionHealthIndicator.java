package org.dw.netty.actuator.health;

import java.util.HashMap;
import java.util.Map;

import org.dw.netty.core.management.DistributedConnectionManager;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty连接健康指示器
 * <p>
 * 为Spring Boot Actuator提供Netty连接的健康状态信息。
 * 通过/actuator/health端点暴露连接状态，可用于外部监控系统。
 *
 * @author praying
 * @date 2024/07/20
 */
@Slf4j
@RequiredArgsConstructor
public class NettyConnectionHealthIndicator implements HealthIndicator {

    private final DistributedConnectionManager connectionManager;
    
    // 配置连接数阈值
    private static final int WARNING_THRESHOLD = 100;
    private static final int CRITICAL_THRESHOLD = 1000;

    @Override
    public Health health() {
        try {
            int connectionCount = connectionManager.getAllConnectionIdsCount();
            Map<String, Object> details = new HashMap<>();
            
            details.put("totalConnections", connectionCount);
            
            // 根据连接数判断健康状态
            if (connectionCount > CRITICAL_THRESHOLD) {
                return Health.down()
                        .withDetails(details)
                        .withDetail("status", "critical")
                        .withDetail("message", "连接数过多，已超过临界阈值")
                        .build();
            } else if (connectionCount > WARNING_THRESHOLD) {
                return Health.status("WARNING")
                        .withDetails(details)
                        .withDetail("status", "warning")
                        .withDetail("message", "连接数较多，接近警告阈值")
                        .build();
            } else {
                return Health.up()
                        .withDetails(details)
                        .withDetail("status", "normal")
                        .build();
            }
        } catch (Exception e) {
            log.error("获取Netty连接健康状态时出错", e);
            return Health.down()
                    .withDetail("error", e.getMessage())
                    .build();
        }
    }
} 