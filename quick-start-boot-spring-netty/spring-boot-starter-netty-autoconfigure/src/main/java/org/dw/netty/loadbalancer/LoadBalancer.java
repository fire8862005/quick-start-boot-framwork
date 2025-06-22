package org.dw.netty.loadbalancer;

import java.util.List;

import org.dw.netty.config.LoadBalancerProperties;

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
     * 获取所有可用节点
     * 
     * @return 可用节点列表
     */
    List<Node> getAvailableNodes();
    
    /**
     * 获取所有节点（包括不可用的）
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
     * 更新节点状态
     * 
     * @param nodeId 节点ID
     * @param available 是否可用
     */
    void updateNodeStatus(String nodeId, boolean available);
    
    /**
     * 获取负载均衡策略
     * 
     * @return 策略
     */
    LoadBalancerProperties.Strategy getStrategy();
    
    /**
     * 获取统计信息
     * 
     * @return 统计信息
     */
    LoadBalancerStats getStats();
    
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
         * 获取节点地址
         * 
         * @return 节点地址
         */
        String getHost();
        
        /**
         * 获取节点端口
         * 
         * @return 节点端口
         */
        int getPort();
        
        /**
         * 获取节点权重
         * 
         * @return 节点权重
         */
        int getWeight();
        
        /**
         * 是否可用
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
         * 获取平均响应时间
         * 
         * @return 平均响应时间（毫秒）
         */
        long getAverageResponseTime();
        
        /**
         * 获取节点标签
         * 
         * @return 节点标签
         */
        List<String> getTags();
        
        /**
         * 检查节点是否健康
         * 
         * @return 是否健康
         */
        boolean isHealthy();
        
        /**
         * 获取最后健康检查时间
         * 
         * @return 最后健康检查时间
         */
        long getLastHealthCheckTime();
    }
    
    /**
     * 负载均衡上下文
     */
    interface LoadBalancerContext {
        /**
         * 获取客户端IP
         * 
         * @return 客户端IP
         */
        String getClientIp();
        
        /**
         * 获取客户端标识符
         * 
         * @return 客户端标识符
         */
        String getClientId();
        
        /**
         * 获取请求类型
         * 
         * @return 请求类型
         */
        String getRequestType();
        
        /**
         * 获取请求参数
         * 
         * @return 请求参数
         */
        Object getRequestData();
        
        /**
         * 获取会话ID
         * 
         * @return 会话ID
         */
        String getSessionId();
        
        /**
         * 获取用户ID
         * 
         * @return 用户ID
         */
        String getUserId();
        
        /**
         * 获取标签过滤条件
         * 
         * @return 标签过滤条件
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
         * 获取平均响应时间
         * 
         * @return 平均响应时间（毫秒）
         */
        long getAverageResponseTime();
        
        /**
         * 获取可用节点数
         * 
         * @return 可用节点数
         */
        int getAvailableNodes();
        
        /**
         * 获取总节点数
         * 
         * @return 总节点数
         */
        int getTotalNodes();
        
        /**
         * 获取各节点的统计信息
         * 
         * @return 节点统计信息
         */
        java.util.Map<String, NodeStats> getNodeStats();
        
        /**
         * 节点统计信息
         */
        interface NodeStats {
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
             * 获取平均响应时间
             * 
             * @return 平均响应时间（毫秒）
             */
            long getAverageResponseTime();
            
            /**
             * 获取当前连接数
             * 
             * @return 当前连接数
             */
            int getCurrentConnections();
        }
    }
} 