package org.dw.netty.core.loadbalancer.health.impl;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.loadbalancer.LoadBalancer.Node;
import org.dw.netty.core.loadbalancer.health.HealthCheckService;
import org.dw.netty.core.loadbalancer.registry.NodeRegistry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 默认健康检查服务实现
 * 
 * @author praying
 * @date 2024/6/13
 * @description DefaultHealthCheckService
 */
@Slf4j
@RequiredArgsConstructor
public class DefaultHealthCheckService implements HealthCheckService {
    
    private final NodeRegistry nodeRegistry;
    private final NettyProperties nettyProperties;
    
    @Override
    public boolean checkNodeHealth(Node node) {
        if (!nettyProperties.getLoadBalancer().isEnabled() || !nettyProperties.getLoadBalancer().getHealthCheck().isEnabled()) {
            return true;
        }
        
        try {
            boolean isHealthy = performHealthCheck(node);
            nodeRegistry.updateNodeStatus(node.getId(), isHealthy);
            
            if (isHealthy) {
                log.debug("节点健康检查通过: {}", node.getId());
            } else {
                log.warn("节点健康检查失败: {}", node.getId());
            }
            
            return isHealthy;
        } catch (Exception e) {
            log.error("节点健康检查异常: {} - {}", node.getId(), e.getMessage());
            nodeRegistry.updateNodeStatus(node.getId(), false);
            return false;
        }
    }
    
    @Override
    public void performHealthCheck() {
        if (!nettyProperties.getLoadBalancer().isEnabled() || !nettyProperties.getLoadBalancer().getHealthCheck().isEnabled()) {
            return;
        }
        
        log.debug("开始执行负载均衡健康检查");
        
        nodeRegistry.getAllNodes().forEach(node -> {
            CompletableFuture.runAsync(() -> checkNodeHealth(node));
        });
    }
    
    @Override
    public boolean isNodeHealthy(String nodeId) {
        Node node = nodeRegistry.getNode(nodeId);
        if (node == null) {
            return false;
        }
        
        return checkNodeHealth(node);
    }
    
    @Override
    public int checkAllNodesHealth() {
        AtomicInteger healthyCount = new AtomicInteger(0);
        
        nodeRegistry.getAllNodes().forEach(node -> {
            if (checkNodeHealth(node)) {
                healthyCount.incrementAndGet();
            }
        });
        
        return healthyCount.get();
    }
    
    /**
     * 执行健康检查
     * 
     * @param node 节点
     * @return 是否健康
     */
    private boolean performHealthCheck(Node node) throws Exception {
        if (node == null) {
            return false;
        }

        HttpURLConnection connection = getConnection(node);

        try {
            connection.connect();
            int responseCode = connection.getResponseCode();
            
            // 记录更详细的健康检查日志
            if (responseCode >= 200 && responseCode < 300) {
                log.debug("节点健康检查成功: {} - 状态码: {}", node.getId(), responseCode);
            } else {
                log.warn("节点健康检查失败: {} - 状态码: {}", node.getId(), responseCode);
            }
            
            return responseCode >= 200 && responseCode < 300;
        } catch (Exception e) {
            log.error("节点健康检查连接异常: {} - {}", node.getId(), e.getMessage());
            throw e;
        } finally {
            log.debug("节点健康检查结束: {},关闭健康检查连接", node.getId());
            connection.disconnect();
        }
    }

    private HttpURLConnection getConnection(Node node) throws IOException {
        NettyProperties.LoadBalancerProperties.HealthCheck config = nettyProperties.getLoadBalancer().getHealthCheck();
        String checkUrl = String.format("http://%s:%d%s",
                node.getHost(),
                node.getPort(),
                config.getPath());

        URL url = new URL(checkUrl);
        return getHttpURLConnection(url, config);
    }

    private static HttpURLConnection getHttpURLConnection(URL url, NettyProperties.LoadBalancerProperties.HealthCheck config) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout((int) TimeUnit.SECONDS.toMillis(config.getTimeout()));
        connection.setReadTimeout((int) TimeUnit.SECONDS.toMillis(config.getTimeout()));
        connection.setRequestMethod("GET");
        // 添加特殊的User-Agent头，标识这是一个健康检查请求
        connection.setRequestProperty("User-Agent", "Netty-HealthCheck-Client");
        // 添加Accept头，明确接受纯文本响应
        connection.setRequestProperty("Accept", "text/plain");
        return connection;
    }
} 