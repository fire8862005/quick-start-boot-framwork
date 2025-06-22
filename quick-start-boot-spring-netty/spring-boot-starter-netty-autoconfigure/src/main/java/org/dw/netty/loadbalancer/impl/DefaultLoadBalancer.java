package org.dw.netty.loadbalancer.impl;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.dw.netty.config.LoadBalancerProperties;
import org.dw.netty.loadbalancer.LoadBalancer;
import org.dw.netty.loadbalancer.strategy.LoadBalancerStrategy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 默认负载均衡器实现
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description DefaultLoadBalancer
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DefaultLoadBalancer implements LoadBalancer {
    
    private final LoadBalancerProperties properties;
    
    @Autowired
    private List<LoadBalancerStrategy> strategies;
    
    private final Map<String, LoadBalancerNode> nodes = new ConcurrentHashMap<>();
    private final Map<String, LoadBalancerStrategy> strategyMap = new ConcurrentHashMap<>();
    
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong successfulRequests = new AtomicLong(0);
    private final AtomicLong failedRequests = new AtomicLong(0);
    
    @Override
    public Node selectNode(LoadBalancerContext context) {
        if (!properties.isEnabled()) {
            log.warn("负载均衡未启用");
            return null;
        }
        
        List<Node> availableNodes = getAvailableNodes();
        if (availableNodes.isEmpty()) {
            log.warn("没有可用的节点");
            return null;
        }
        
        // 根据标签过滤节点
        if (context.getRequiredTags() != null && !context.getRequiredTags().isEmpty()) {
            availableNodes = availableNodes.stream()
                    .filter(node -> node.getTags().containsAll(context.getRequiredTags()))
                    .collect(Collectors.toList());
            
            if (availableNodes.isEmpty()) {
                log.warn("没有满足标签要求的可用节点: {}", context.getRequiredTags());
                return null;
            }
        }
        
        // 获取对应的策略
        LoadBalancerStrategy strategy = getStrategy(properties.getStrategy());
        if (strategy == null) {
            log.error("未找到负载均衡策略: {}", properties.getStrategy());
            return null;
        }
        
        // 选择节点
        Node selectedNode = strategy.selectNode(availableNodes, context);
        if (selectedNode != null) {
            totalRequests.incrementAndGet();
            log.debug("负载均衡选择节点: {} -> {}", strategy.getStrategyName(), selectedNode.getId());
        }
        
        return selectedNode;
    }
    
    @Override
    public List<Node> getAvailableNodes() {
        return nodes.values().stream()
                .filter(LoadBalancerNode::isAvailable)
                .collect(Collectors.toList());
    }
    
    @Override
    public List<Node> getAllNodes() {
        return List.copyOf(nodes.values());
    }
    
    @Override
    public void addNode(Node node) {
        if (node instanceof LoadBalancerNode) {
            nodes.put(node.getId(), (LoadBalancerNode) node);
            log.info("添加负载均衡节点: {}", node.getId());
        } else {
            log.warn("不支持的节点类型: {}", node.getClass().getSimpleName());
        }
    }
    
    @Override
    public void removeNode(String nodeId) {
        LoadBalancerNode removed = nodes.remove(nodeId);
        if (removed != null) {
            log.info("移除负载均衡节点: {}", nodeId);
        }
    }
    
    @Override
    public void updateNodeStatus(String nodeId, boolean available) {
        LoadBalancerNode node = nodes.get(nodeId);
        if (node != null) {
            node.setAvailable(available);
            log.info("更新节点状态: {} -> {}", nodeId, available ? "可用" : "不可用");
        }
    }
    
    @Override
    public LoadBalancerProperties.Strategy getStrategy() {
        return properties.getStrategy();
    }
    
    @Override
    public LoadBalancerStats getStats() {
        return new DefaultLoadBalancerStats();
    }
    
    /**
     * 获取负载均衡策略
     */
    private LoadBalancerStrategy getStrategy(LoadBalancerProperties.Strategy strategy) {
        return strategyMap.computeIfAbsent(strategy.name(), key -> {
            for (LoadBalancerStrategy s : strategies) {
                if (s.getStrategyName().equalsIgnoreCase(key) || 
                    s.getStrategyName().equalsIgnoreCase(key.replace("_", ""))) {
                    return s;
                }
            }
            return null;
        });
    }
    
    /**
     * 记录请求成功
     */
    public void recordSuccess(String nodeId) {
        successfulRequests.incrementAndGet();
        LoadBalancerNode node = nodes.get(nodeId);
        if (node != null) {
            node.recordSuccess();
        }
    }
    
    /**
     * 记录请求失败
     */
    public void recordFailure(String nodeId) {
        failedRequests.incrementAndGet();
        LoadBalancerNode node = nodes.get(nodeId);
        if (node != null) {
            node.recordFailure();
        }
    }
    
    /**
     * 更新节点连接数
     */
    public void updateConnectionCount(String nodeId, int connectionCount) {
        LoadBalancerNode node = nodes.get(nodeId);
        if (node != null) {
            node.setCurrentConnections(connectionCount);
        }
    }
    
    /**
     * 默认负载均衡节点实现
     */
    public static class LoadBalancerNode implements Node {
        private final String id;
        private final String host;
        private final int port;
        private final int weight;
        private final int maxConnections;
        private final List<String> tags;
        
        private volatile boolean available = true;
        private volatile int currentConnections = 0;
        private volatile long averageResponseTime = 0;
        private volatile long lastHealthCheckTime = System.currentTimeMillis();
        
        private final AtomicLong requests = new AtomicLong(0);
        private final AtomicLong successfulRequests = new AtomicLong(0);
        private final AtomicLong failedRequests = new AtomicLong(0);
        private final AtomicLong totalResponseTime = new AtomicLong(0);
        
        public LoadBalancerNode(String id, String host, int port, int weight, 
                               int maxConnections, List<String> tags) {
            this.id = id;
            this.host = host;
            this.port = port;
            this.weight = weight;
            this.maxConnections = maxConnections;
            this.tags = tags != null ? List.copyOf(tags) : List.of();
        }
        
        @Override
        public String getId() {
            return id;
        }
        
        @Override
        public String getHost() {
            return host;
        }
        
        @Override
        public int getPort() {
            return port;
        }
        
        @Override
        public int getWeight() {
            return weight;
        }
        
        @Override
        public boolean isAvailable() {
            return available && currentConnections < maxConnections;
        }
        
        @Override
        public int getCurrentConnections() {
            return currentConnections;
        }
        
        @Override
        public int getMaxConnections() {
            return maxConnections;
        }
        
        @Override
        public long getAverageResponseTime() {
            return averageResponseTime;
        }
        
        @Override
        public List<String> getTags() {
            return tags;
        }
        
        @Override
        public boolean isHealthy() {
            return available && System.currentTimeMillis() - lastHealthCheckTime < 60000;
        }
        
        @Override
        public long getLastHealthCheckTime() {
            return lastHealthCheckTime;
        }
        
        public void setAvailable(boolean available) {
            this.available = available;
        }
        
        public void setCurrentConnections(int currentConnections) {
            this.currentConnections = currentConnections;
        }
        
        public void recordSuccess() {
            requests.incrementAndGet();
            successfulRequests.incrementAndGet();
        }
        
        public void recordFailure() {
            requests.incrementAndGet();
            failedRequests.incrementAndGet();
        }
        
        public void recordResponseTime(long responseTime) {
            long total = totalResponseTime.addAndGet(responseTime);
            long count = successfulRequests.get();
            if (count > 0) {
                this.averageResponseTime = (long) ((double) total / count);
            }
        }
        
        public void updateHealthCheckTime() {
            this.lastHealthCheckTime = System.currentTimeMillis();
        }
    }
    
    /**
     * 默认负载均衡统计信息实现
     */
    private class DefaultLoadBalancerStats implements LoadBalancerStats {
        @Override
        public long getTotalRequests() {
            return totalRequests.get();
        }
        
        @Override
        public long getSuccessfulRequests() {
            return successfulRequests.get();
        }
        
        @Override
        public long getFailedRequests() {
            return failedRequests.get();
        }
        
        @Override
        public long getAverageResponseTime() {
            return (long) nodes.values().stream()
                    .mapToLong(LoadBalancerNode::getAverageResponseTime)
                    .average()
                    .orElse(0.0);
        }
        
        @Override
        public int getAvailableNodes() {
            return (int) nodes.values().stream()
                    .filter(LoadBalancerNode::isAvailable)
                    .count();
        }
        
        @Override
        public int getTotalNodes() {
            return nodes.size();
        }
        
        @Override
        public Map<String, NodeStats> getNodeStats() {
            return nodes.entrySet().stream()
                    .collect(Collectors.toMap(
                            Map.Entry::getKey,
                            entry -> new DefaultNodeStats(entry.getValue())
                    ));
        }
    }
    
    /**
     * 默认节点统计信息实现
     */
    private static class DefaultNodeStats implements LoadBalancerStats.NodeStats {
        private final LoadBalancerNode node;
        
        public DefaultNodeStats(LoadBalancerNode node) {
            this.node = node;
        }
        
        @Override
        public long getRequests() {
            return node.requests.get();
        }
        
        @Override
        public long getSuccessfulRequests() {
            return node.successfulRequests.get();
        }
        
        @Override
        public long getFailedRequests() {
            return node.failedRequests.get();
        }
        
        @Override
        public long getAverageResponseTime() {
            return node.getAverageResponseTime();
        }
        
        @Override
        public int getCurrentConnections() {
            return node.getCurrentConnections();
        }
    }
} 