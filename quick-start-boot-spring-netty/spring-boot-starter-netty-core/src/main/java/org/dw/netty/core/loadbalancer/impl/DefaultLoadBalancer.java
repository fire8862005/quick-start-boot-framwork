package org.dw.netty.core.loadbalancer.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.loadbalancer.LoadBalancer;
import org.dw.netty.core.loadbalancer.registry.NodeRegistry;
import org.dw.netty.core.loadbalancer.registry.StrategyRegistry;
import org.dw.netty.core.loadbalancer.strategy.LoadBalancerStrategy;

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
@RequiredArgsConstructor
public class DefaultLoadBalancer implements LoadBalancer {
    
    private final NodeRegistry nodeRegistry;
    private final StrategyRegistry strategyRegistry;
    private final NettyProperties nettyProperties;
    
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong successfulRequests = new AtomicLong(0);
    private final AtomicLong failedRequests = new AtomicLong(0);
    
    // 节点统计信息映射表
    private final Map<String, DefaultNodeStats> nodeStatsMap = new ConcurrentHashMap<>();
    
    @Override
    public Node selectNode(LoadBalancerContext context) {
        if (!nettyProperties.getLoadBalancer().isEnabled()) {
            log.warn("负载均衡未启用");
            return null;
        }
        
        List<Node> availableNodes = nodeRegistry.getAvailableNodes();
        if (availableNodes.isEmpty()) {
            log.warn("没有可用的节点");
            return null;
        }
        
        // 根据标签过滤节点
        if (context.getRequiredTags() != null && !context.getRequiredTags().isEmpty()) {
            availableNodes = availableNodes.stream()
                    .filter(node -> new HashSet<>(node.getTags()).containsAll(context.getRequiredTags()))
                    .collect(Collectors.toList());
            
            if (availableNodes.isEmpty()) {
                log.warn("没有满足标签要求的可用节点: {}", context.getRequiredTags());
                return null;
            }
        }
        
        // 获取对应的策略
        LoadBalancerStrategy strategy = strategyRegistry.getStrategy(nettyProperties.getLoadBalancer().getStrategy());
        if (strategy == null) {
            log.error("未找到负载均衡策略: {}", nettyProperties.getLoadBalancer().getStrategy());
            return null;
        }
        
        // 选择节点
        Node selectedNode = strategy.selectNode(availableNodes, context);
        if (selectedNode != null) {
            totalRequests.incrementAndGet();
            
            // 更新节点统计信息
            DefaultNodeStats stats = getOrCreateNodeStats(selectedNode.getId());
            stats.incrementRequests();
            
            log.debug("负载均衡选择节点: {} -> {}", strategy.getStrategyName(), selectedNode.getId());
        }
        
        return selectedNode;
    }
    
    @Override
    public LoadBalancerStats getStats() {
        return new DefaultLoadBalancerStats();
    }
    
    @Override
    public NettyProperties.LoadBalancerProperties.Strategy getStrategy() {
        return nettyProperties.getLoadBalancer().getStrategy();
    }
    
    @Override
    public List<Node> getAvailableNodes() {
        return nodeRegistry.getAvailableNodes();
    }
    
    @Override
    public List<Node> getAllNodes() {
        return nodeRegistry.getAllNodes();
    }
    
    @Override
    public void addNode(Node node) {
        nodeRegistry.registerNode(node);
    }
    
    @Override
    public void removeNode(String nodeId) {
        nodeRegistry.unregisterNode(nodeId);
    }
    
    /**
     * 记录请求成功
     * 
     * @param nodeId 节点ID
     * @param responseTime 响应时间（毫秒）
     */
    public void recordSuccess(String nodeId, long responseTime) {
        successfulRequests.incrementAndGet();
        
        // 更新节点统计信息
        DefaultNodeStats stats = getOrCreateNodeStats(nodeId);
        stats.incrementSuccessfulRequests();
        stats.updateResponseTime(responseTime);
    }
    
    /**
     * 记录请求失败
     * 
     * @param nodeId 节点ID
     */
    public void recordFailure(String nodeId) {
        failedRequests.incrementAndGet();
        
        // 更新节点统计信息
        DefaultNodeStats stats = getOrCreateNodeStats(nodeId);
        stats.incrementFailedRequests();
    }
    
    /**
     * 获取或创建节点统计信息
     * 
     * @param nodeId 节点ID
     * @return 节点统计信息
     */
    private DefaultNodeStats getOrCreateNodeStats(String nodeId) {
        return nodeStatsMap.computeIfAbsent(nodeId, id -> new DefaultNodeStats(id));
    }
    
    /**
     * 默认负载均衡统计信息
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
        public int getAvailableNodeCount() {
            return nodeRegistry.getAvailableNodes().size();
        }
        
        @Override
        public int getTotalNodeCount() {
            return nodeRegistry.getAllNodes().size();
        }
        
        @Override
        public NodeStats getNodeStats(String nodeId) {
            return nodeStatsMap.get(nodeId);
        }
        
        @Override
        public Map<String, NodeStats> getAllNodeStats() {
            return new ConcurrentHashMap<>(nodeStatsMap);
        }
    }
    
    /**
     * 默认节点统计信息
     */
    private class DefaultNodeStats implements LoadBalancerStats.NodeStats {
        
        private final String nodeId;
        private final AtomicLong requests = new AtomicLong(0);
        private final AtomicLong successfulRequests = new AtomicLong(0);
        private final AtomicLong failedRequests = new AtomicLong(0);
        private final AtomicLong totalResponseTime = new AtomicLong(0);
        private final AtomicLong responseCount = new AtomicLong(0);
        
        public DefaultNodeStats(String nodeId) {
            this.nodeId = nodeId;
        }
        
        @Override
        public String getNodeId() {
            return nodeId;
        }
        
        @Override
        public long getRequests() {
            return requests.get();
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
        public int getCurrentConnections() {
            Node node = nodeRegistry.getNode(nodeId);
            return node != null ? node.getCurrentConnections() : 0;
        }
        
        @Override
        public long getAverageResponseTime() {
            long count = responseCount.get();
            return count > 0 ? totalResponseTime.get() / count : 0;
        }
        
        @Override
        public boolean isAvailable() {
            Node node = nodeRegistry.getNode(nodeId);
            return node != null && node.isAvailable();
        }
        
        /**
         * 增加请求计数
         */
        public void incrementRequests() {
            requests.incrementAndGet();
        }
        
        /**
         * 增加成功请求计数
         */
        public void incrementSuccessfulRequests() {
            successfulRequests.incrementAndGet();
        }
        
        /**
         * 增加失败请求计数
         */
        public void incrementFailedRequests() {
            failedRequests.incrementAndGet();
        }
        
        /**
         * 更新响应时间
         * 
         * @param responseTime 响应时间（毫秒）
         */
        public void updateResponseTime(long responseTime) {
            totalResponseTime.addAndGet(responseTime);
            responseCount.incrementAndGet();
        }
    }
    
    /**
     * 默认负载均衡上下文
     */
    public static class DefaultLoadBalancerContext implements LoadBalancerContext {
        
        private final String clientId;
        private final String sessionId;
        private final List<String> requiredTags;
        
        public DefaultLoadBalancerContext(String clientId) {
            this(clientId, null, null);
        }
        
        public DefaultLoadBalancerContext(String clientId, String sessionId, List<String> requiredTags) {
            this.clientId = clientId;
            this.sessionId = sessionId;
            this.requiredTags = requiredTags;
        }
        
        @Override
        public String getClientId() {
            return clientId;
        }
        
        @Override
        public String getSessionId() {
            return sessionId;
        }
        
        @Override
        public List<String> getRequiredTags() {
            return requiredTags;
        }
    }
    
    /**
     * 默认负载均衡节点
     */
    public static class LoadBalancerNode extends DefaultNode {

        /**
         * 私有构造函数，防止外部直接实例化。
         */
        private LoadBalancerNode(Builder builder) {
            super(builder.id, builder.host, builder.port, builder.weight, builder.maxConnections, builder.tags);
        }

        /**
         * 定义Builder类用于构建LoadBalancerNode对象。
         */
        public static class Builder {
            /**
             * 节点ID
             */
            private final String id;
            /**
             * 主机地址
             */
            private final String host;
            /**
             * 端口
             */
            private final int port;
            /**
             * 权重
             */
            private int weight;
            /**
             * 最大连接数
             */
            private int maxConnections;
            /**
             * 标签
             */
            private List<String> tags;

            public Builder(String id, String host, int port) {
                this.id = id;
                this.host = host;
                this.port = port;
            }

            public Builder weight(int val) {
                weight = val;
                return this;
            }

            public Builder maxConnections(int val) {
                maxConnections = val;
                return this;
            }

            public Builder tags(List<String> val) {
                tags = val;
                return this;
            }

            // 构建方法，返回一个根据Builder设置参数构建的LoadBalancerNode对象。
            public LoadBalancerNode build() {
                if (tags == null) {
                    tags = new ArrayList<>(); // 如果没有提供标签，则初始化为空列表
                }
                return new LoadBalancerNode(this);
            }
        }
    }
} 