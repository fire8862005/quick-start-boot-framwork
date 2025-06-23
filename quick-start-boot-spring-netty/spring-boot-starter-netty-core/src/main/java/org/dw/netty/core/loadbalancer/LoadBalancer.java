package org.dw.netty.core.loadbalancer;

import java.util.List;

import org.dw.netty.common.support.NettyProperties;


/**
 * 负载均衡器接口
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoadBalancer
 */
public interface LoadBalancer {
    
    /**
     * 选择下一个可用的节点
     * 
     * @param context 负载均衡上下文
     * @return 选中的节点
     */
    Node selectNode(LoadBalancerContext context);
    
    /**
     * 获取统计信息
     * 
     * @return 统计信息
     */
    LoadBalancerStats getStats();
    
    /**
     * 获取当前使用的负载均衡策略
     * 
     * @return 负载均衡策略
     */
    NettyProperties.LoadBalancerProperties.Strategy getStrategy();
    
    /**
     * 获取所有可用节点
     * 
     * @return 可用节点列表
     */
    List<Node> getAvailableNodes();
    
    /**
     * 获取所有节点
     * 
     * @return 所有节点列表
     */
    List<Node> getAllNodes();
    
    /**
     * 添加节点
     * 
     * @param node 节点
     */
    void addNode(Node node);
    
    /**
     * 移除节点
     * 
     * @param nodeId 节点ID
     */
    void removeNode(String nodeId);
    
    /**
     * 负载均衡节点
     */
    interface Node {
        /**
         * 获取节点ID
         * 
         * @return 节点ID
         */
        String getId();
        
        /**
         * 获取节点主机地址
         * 
         * @return 主机地址
         */
        String getHost();
        
        /**
         * 获取节点端口
         * 
         * @return 端口
         */
        int getPort();
        
        /**
         * 获取节点权重
         * 
         * @return 权重
         */
        int getWeight();
        
        /**
         * 检查节点是否可用
         * 
         * @return 是否可用
         */
        boolean isAvailable();
        
        /**
         * 获取当前连接数
         * 
         * @return 当前连接数
         */
        int getCurrentConnections();
        
        /**
         * 获取最大连接数
         * 
         * @return 最大连接数
         */
        int getMaxConnections();
        
        /**
         * 获取节点标签
         * 
         * @return 标签列表
         */
        List<String> getTags();
    }
    
    /**
     * 负载均衡上下文
     */
    interface LoadBalancerContext {
        /**
         * 获取客户端ID
         * 
         * @return 客户端ID
         */
        String getClientId();
        
        /**
         * 获取会话ID
         * 
         * @return 会话ID
         */
        String getSessionId();
        
        /**
         * 获取必需标签
         * 
         * @return 必需标签列表
         */
        List<String> getRequiredTags();
    }
    
    /**
     * 负载均衡统计信息
     */
    interface LoadBalancerStats {
        /**
         * 获取总请求数
         * 
         * @return 总请求数
         */
        long getTotalRequests();
        
        /**
         * 获取成功请求数
         * 
         * @return 成功请求数
         */
        long getSuccessfulRequests();
        
        /**
         * 获取失败请求数
         * 
         * @return 失败请求数
         */
        long getFailedRequests();
        
        /**
         * 获取可用节点数
         * 
         * @return 可用节点数
         */
        int getAvailableNodeCount();
        
        /**
         * 获取总节点数
         * 
         * @return 总节点数
         */
        int getTotalNodeCount();
        
        /**
         * 获取节点统计信息
         * 
         * @param nodeId 节点ID
         * @return 节点统计信息
         */
        NodeStats getNodeStats(String nodeId);
        
        /**
         * 获取所有节点统计信息
         * 
         * @return 所有节点统计信息
         */
        java.util.Map<String, NodeStats> getAllNodeStats();
        
        /**
         * 节点统计信息
         */
        interface NodeStats {
            /**
             * 获取节点ID
             * 
             * @return 节点ID
             */
            String getNodeId();
            
            /**
             * 获取请求数
             * 
             * @return 请求数
             */
            long getRequests();
            
            /**
             * 获取成功请求数
             * 
             * @return 成功请求数
             */
            long getSuccessfulRequests();
            
            /**
             * 获取失败请求数
             * 
             * @return 失败请求数
             */
            long getFailedRequests();
            
            /**
             * 获取当前连接数
             * 
             * @return 当前连接数
             */
            int getCurrentConnections();
            
            /**
             * 获取平均响应时间
             * 
             * @return 平均响应时间
             */
            long getAverageResponseTime();
            
            /**
             * 是否可用
             * 
             * @return 是否可用
             */
            boolean isAvailable();
        }
    }
} 