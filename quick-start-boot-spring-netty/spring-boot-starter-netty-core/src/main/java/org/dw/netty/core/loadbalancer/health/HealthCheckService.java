package org.dw.netty.core.loadbalancer.health;

import org.dw.netty.core.loadbalancer.LoadBalancer.Node;

/**
 * 健康检查服务接口
 * 
 * @author praying
 * @date 2024/6/13
 * @description HealthCheckService
 */
public interface HealthCheckService {
    
    /**
     * 检查节点健康状态
     * 
     * @param node 节点
     * @return 是否健康
     */
    boolean checkNodeHealth(Node node);
    
    /**
     * 执行健康检查
     * 定期检查所有节点的健康状态
     */
    void performHealthCheck();
    
    /**
     * 检查节点是否健康
     * 
     * @param nodeId 节点ID
     * @return 是否健康
     */
    boolean isNodeHealthy(String nodeId);
    
    /**
     * 检查所有节点健康状态
     * 
     * @return 健康节点数量
     */
    int checkAllNodesHealth();
} 