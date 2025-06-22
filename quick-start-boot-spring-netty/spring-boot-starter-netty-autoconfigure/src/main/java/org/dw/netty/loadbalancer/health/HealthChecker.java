package org.dw.netty.loadbalancer.health;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.dw.netty.config.LoadBalancerProperties;
import org.dw.netty.loadbalancer.LoadBalancer;
import org.dw.netty.loadbalancer.impl.DefaultLoadBalancer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 负载均衡健康检查服务
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description HealthChecker
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HealthChecker {
    
    private final LoadBalancer loadBalancer;
    private final LoadBalancerProperties properties;
    
    /**
     * 定期健康检查
     */
    @Scheduled(fixedDelayString = "${netty.load-balancer.health-check.interval:30}s")
    public void performHealthCheck() {
        if (!properties.isEnabled() || !properties.getHealthCheck().isEnabled()) {
            return;
        }
        
        log.debug("开始执行负载均衡健康检查");
        
        loadBalancer.getAllNodes().forEach(node -> {
            CompletableFuture.runAsync(() -> checkNodeHealth(node));
        });
    }
    
    /**
     * 检查单个节点健康状态
     * 
     * @param node 节点
     */
    private void checkNodeHealth(LoadBalancer.Node node) {
        try {
            boolean isHealthy = performHealthCheck(node);
            loadBalancer.updateNodeStatus(node.getId(), isHealthy);
            
            if (isHealthy) {
                log.debug("节点健康检查通过: {}", node.getId());
            } else {
                log.warn("节点健康检查失败: {}", node.getId());
            }
        } catch (Exception e) {
            log.error("节点健康检查异常: {} - {}", node.getId(), e.getMessage());
            loadBalancer.updateNodeStatus(node.getId(), false);
        }
    }
    
    /**
     * 执行健康检查
     * 
     * @param node 节点
     * @return 是否健康
     */
    private boolean performHealthCheck(LoadBalancer.Node node) {
        String healthCheckUrl = buildHealthCheckUrl(node);
        if (healthCheckUrl == null) {
            log.warn("无法构建健康检查URL: {}", node.getId());
            return false;
        }
        
        HttpURLConnection connection = null;
        try {
            URL url = new URL(healthCheckUrl);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(properties.getHealthCheck().getTimeout() * 1000);
            connection.setReadTimeout(properties.getHealthCheck().getTimeout() * 1000);
            
            int responseCode = connection.getResponseCode();
            boolean isHealthy = responseCode >= 200 && responseCode < 300;
            
            log.debug("健康检查结果: {} -> {} (状态码: {})", 
                node.getId(), isHealthy ? "健康" : "不健康", responseCode);
            
            return isHealthy;
        } catch (Exception e) {
            log.debug("健康检查异常: {} - {}", node.getId(), e.getMessage());
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
    
    /**
     * 构建健康检查URL
     * 
     * @param node 节点
     * @return 健康检查URL
     */
    private String buildHealthCheckUrl(LoadBalancer.Node node) {
        // 优先使用节点配置的健康检查URL
        if (node instanceof DefaultLoadBalancer.LoadBalancerNode) {
            // 这里需要根据实际实现来获取健康检查URL
            // 暂时使用默认的健康检查路径
        }
        
        // 使用默认的健康检查URL构建规则
        String protocol = "http"; // 可以根据配置调整
        String path = properties.getHealthCheck().getPath();
        
        return String.format("%s://%s:%d%s", protocol, node.getHost(), node.getPort(), path);
    }
    
    /**
     * 手动触发健康检查
     * 
     * @param nodeId 节点ID
     * @return 是否健康
     */
    public boolean checkNodeHealth(String nodeId) {
        LoadBalancer.Node node = loadBalancer.getAllNodes().stream()
                .filter(n -> n.getId().equals(nodeId))
                .findFirst()
                .orElse(null);
        
        if (node == null) {
            log.warn("节点不存在: {}", nodeId);
            return false;
        }
        
        return performHealthCheck(node);
    }
    
    /**
     * 检查所有节点健康状态
     * 
     * @return 健康节点数量
     */
    public int checkAllNodesHealth() {
        if (!properties.isEnabled() || !properties.getHealthCheck().isEnabled()) {
            return 0;
        }
        
        log.info("开始检查所有节点健康状态");
        
        long startTime = System.currentTimeMillis();
        int healthyCount = 0;
        
        for (LoadBalancer.Node node : loadBalancer.getAllNodes()) {
            try {
                boolean isHealthy = performHealthCheck(node);
                loadBalancer.updateNodeStatus(node.getId(), isHealthy);
                
                if (isHealthy) {
                    healthyCount++;
                }
                
                // 避免过于频繁的请求
                TimeUnit.MILLISECONDS.sleep(100);
            } catch (Exception e) {
                log.error("检查节点健康状态异常: {} - {}", node.getId(), e.getMessage());
                loadBalancer.updateNodeStatus(node.getId(), false);
            }
        }
        
        long duration = System.currentTimeMillis() - startTime;
        log.info("健康检查完成: {}/{} 节点健康，耗时: {}ms", 
            healthyCount, loadBalancer.getAllNodes().size(), duration);
        
        return healthyCount;
    }
} 