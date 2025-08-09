package org.dw.netty.core.loadbalancer.service.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.loadbalancer.LoadBalancer;
import org.dw.netty.core.loadbalancer.health.HealthCheckService;
import org.dw.netty.core.loadbalancer.impl.DefaultLoadBalancer;
import org.dw.netty.core.loadbalancer.registry.NodeRegistry;
import org.dw.netty.core.loadbalancer.service.LoadBalancerService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 负载均衡服务实现
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoadBalancerServiceImpl
 */
@Slf4j
@RequiredArgsConstructor
public class DefaultLoadBalancerService implements LoadBalancerService {
    
    private final LoadBalancer loadBalancer;
    private final NettyProperties nettyProperties;
    private final HealthCheckService healthCheckService;
    private final NodeRegistry nodeRegistry;
    
    @Override
    public LoadBalancer.Node selectNode(LoadBalancer.LoadBalancerContext context) {
        return loadBalancer.selectNode(context);
    }
    
    @Override
    public LoadBalancer.Node selectNode(String clientId) {
        LoadBalancer.LoadBalancerContext context = createSimpleContext(clientId);
        return loadBalancer.selectNode(context);
    }
    
    @Override
    public LoadBalancer.Node selectNode(String clientId, List<String> requiredTags) {
        LoadBalancer.LoadBalancerContext context = createContextWithTags(clientId, requiredTags);
        return loadBalancer.selectNode(context);
    }
    
    @Override
    public List<LoadBalancer.Node> getAvailableNodes() {
        return loadBalancer.getAvailableNodes();
    }
    
    @Override
    public List<LoadBalancer.Node> getAllNodes() {
        return loadBalancer.getAllNodes();
    }
    
    @Override
    public void addNode(String nodeId, String host, int port, int weight, int maxConnections, List<String> tags) {
        DefaultLoadBalancer.LoadBalancerNode node = new DefaultLoadBalancer.LoadBalancerNode.Builder(nodeId, host, port)
                .weight(weight)
                .maxConnections(maxConnections)
                .tags(tags)
                .build();
        loadBalancer.addNode(node);
        log.info("添加负载均衡节点: {} ({}:{})", nodeId, host, port);
    }
    
    @Override
    public void removeNode(String nodeId) {
        loadBalancer.removeNode(nodeId);
        log.info("移除负载均衡节点: {}", nodeId);
    }
    
    @Override
    public void updateNodeStatus(String nodeId, boolean available) {
        nodeRegistry.updateNodeStatus(nodeId, available);
        log.info("更新节点状态: {} -> {}", nodeId, available ? "可用" : "不可用");
    }
    
    @Override
    public void updateNodeWeight(String nodeId, int weight) {
        nodeRegistry.updateNodeWeight(nodeId, weight);
        log.info("更新节点权重: {} -> {}", nodeId, weight);
    }
    
    @Override
    public void updateNodeMaxConnections(String nodeId, int maxConnections) {
        nodeRegistry.updateNodeMaxConnections(nodeId, maxConnections);
        log.info("更新节点最大连接数: {} -> {}", nodeId, maxConnections);
    }
    
    @Override
    public void updateNodeTags(String nodeId, List<String> tags) {
        nodeRegistry.updateNodeTags(nodeId, tags);
        log.info("更新节点标签: {} -> {}", nodeId, tags);
    }
    
    @Override
    public boolean isNodeAvailable(String nodeId) {
        return nodeRegistry.isNodeAvailable(nodeId);
    }
    
    @Override
    public boolean isNodeHealthy(String nodeId) {
        return healthCheckService.isNodeHealthy(nodeId);
    }
    
    @Override
    public boolean checkNodeHealth(String nodeId) {
        if (healthCheckService != null) {
            return healthCheckService.isNodeHealthy(nodeId);
        }
        return false;
    }
    
    @Override
    public int checkAllNodesHealth() {
        if (healthCheckService != null) {
            return healthCheckService.checkAllNodesHealth();
        }
        return 0;
    }
    
    @Override
    public LoadBalancer.LoadBalancerStats getStats() {
        return loadBalancer.getStats();
    }
    
    @Override
    public LoadBalancer.LoadBalancerStats.NodeStats getNodeStats(String nodeId) {
        return loadBalancer.getStats().getNodeStats(nodeId);
    }
    
    @Override
    public Map<String, LoadBalancer.LoadBalancerStats.NodeStats> getAllNodeStats() {
        return loadBalancer.getStats().getAllNodeStats();
    }
    
    @Override
    public Map<String, Object> getConfiguration() {
        Map<String, Object> config = new HashMap<>();
        config.put("enabled", nettyProperties.isEnabled());
        config.put("strategy", nettyProperties.getLoadBalancer().getStrategy().name());
        config.put("healthCheck", Map.of(
                "enabled", nettyProperties.getLoadBalancer().getHealthCheck().isEnabled(),
                "interval", nettyProperties.getLoadBalancer().getHealthCheck().getInterval(),
                "timeout", nettyProperties.getLoadBalancer().getHealthCheck().getTimeout(),
                "path", nettyProperties.getLoadBalancer().getHealthCheck().getPath()
        ));
        config.put("failover", Map.of(
                "enabled", nettyProperties.getLoadBalancer().getFailover().isEnabled(),
                "strategy", nettyProperties.getLoadBalancer().getFailover().getStrategy().name(),
                "maxRetries", nettyProperties.getLoadBalancer().getFailover().getMaxRetries(),
                "retryInterval", nettyProperties.getLoadBalancer().getFailover().getRetryInterval()
        ));
        return config;
    }
    
    @Override
    public boolean isEnabled() {
        return nettyProperties.getLoadBalancer().isEnabled();
    }
    
    @Override
    public String getCurrentStrategy() {
        return nettyProperties.getLoadBalancer().getStrategy().name();
    }
    
    @Override
    public int getAvailableNodeCount() {
        return loadBalancer.getStats().getAvailableNodeCount();
    }
    
    @Override
    public int getTotalNodeCount() {
        return loadBalancer.getStats().getTotalNodeCount();
    }
    
    /**
     * 创建简单的负载均衡上下文
     * 
     * @param clientId 客户端ID
     * @return 负载均衡上下文
     */
    private LoadBalancer.LoadBalancerContext createSimpleContext(String clientId) {
        return new LoadBalancer.LoadBalancerContext() {
            @Override
            public String getClientId() {
                return clientId;
            }
            
            @Override
            public String getSessionId() {
                return null;
            }
            
            @Override
            public List<String> getRequiredTags() {
                return null;
            }
        };
    }
    
    /**
     * 创建带标签的负载均衡上下文
     * 
     * @param clientId 客户端ID
     * @param requiredTags 必需标签
     * @return 负载均衡上下文
     */
    private LoadBalancer.LoadBalancerContext createContextWithTags(String clientId, List<String> requiredTags) {
        return new LoadBalancer.LoadBalancerContext() {
            @Override
            public String getClientId() {
                return clientId;
            }
            
            @Override
            public String getSessionId() {
                return null;
            }
            
            @Override
            public List<String> getRequiredTags() {
                return requiredTags;
            }
        };
    }
} 