package org.dw.netty.core.loadbalancer.service;

import java.util.List;
import java.util.Map;

import org.dw.netty.core.loadbalancer.LoadBalancer;


/**
 * 负载均衡服务接口，提供用户友好的负载均衡管理API
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoadBalancerService
 */
public interface LoadBalancerService {
    
    /**
     * 选择下一个可用节点
     * 
     * @param context 负载均衡上下文
     * @return 选中的节点
     */
    LoadBalancer.Node selectNode(LoadBalancer.LoadBalancerContext context);
    
    /**
     * 选择下一个可用节点（简化版本）
     * 
     * @param clientId 客户端ID
     * @return 选中的节点
     */
    LoadBalancer.Node selectNode(String clientId);
    
    /**
     * 选择下一个可用节点（带标签过滤）
     * 
     * @param clientId 客户端ID
     * @param requiredTags 必需标签
     * @return 选中的节点
     */
    LoadBalancer.Node selectNode(String clientId, List<String> requiredTags);
    
    /**
     * 获取所有可用节点
     * 
     * @return 可用节点列表
     */
    List<LoadBalancer.Node> getAvailableNodes();
    
    /**
     * 获取所有节点
     * 
     * @return 所有节点列表
     */
    List<LoadBalancer.Node> getAllNodes();
    
    /**
     * 添加节点
     * 
     * @param nodeId 节点ID
     * @param host 节点地址
     * @param port 节点端口
     * @param weight 节点权重
     * @param maxConnections 最大连接数
     * @param tags 节点标签
     */
    void addNode(String nodeId, String host, int port, int weight, int maxConnections, List<String> tags);
    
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
     * 更新节点权重
     * 
     * @param nodeId 节点ID
     * @param weight 新权重
     */
    void updateNodeWeight(String nodeId, int weight);
    
    /**
     * 更新节点最大连接数
     * 
     * @param nodeId 节点ID
     * @param maxConnections 最大连接数
     */
    void updateNodeMaxConnections(String nodeId, int maxConnections);
    
    /**
     * 更新节点标签
     * 
     * @param nodeId 节点ID
     * @param tags 新标签
     */
    void updateNodeTags(String nodeId, List<String> tags);
    
    /**
     * 检查节点是否可用
     * 
     * @param nodeId 节点ID
     * @return 是否可用
     */
    boolean isNodeAvailable(String nodeId);
    
    /**
     * 检查节点是否健康
     * 
     * @param nodeId 节点ID
     * @return 是否健康
     */
    boolean isNodeHealthy(String nodeId);
    
    /**
     * 手动触发节点健康检查
     * 
     * @param nodeId 节点ID
     * @return 是否健康
     */
    boolean checkNodeHealth(String nodeId);
    
    /**
     * 检查所有节点健康状态
     * 
     * @return 健康节点数量
     */
    int checkAllNodesHealth();
    
    /**
     * 获取负载均衡统计信息
     * 
     * @return 统计信息
     */
    LoadBalancer.LoadBalancerStats getStats();
    
    /**
     * 获取节点统计信息
     * 
     * @param nodeId 节点ID
     * @return 节点统计信息
     */
    LoadBalancer.LoadBalancerStats.NodeStats getNodeStats(String nodeId);
    
    /**
     * 获取所有节点统计信息
     * 
     * @return 所有节点统计信息
     */
    Map<String, LoadBalancer.LoadBalancerStats.NodeStats> getAllNodeStats();
    
    /**
     * 获取负载均衡配置信息
     * 
     * @return 配置信息
     */
    Map<String, Object> getConfiguration();
    
    /**
     * 是否启用负载均衡
     * 
     * @return 是否启用
     */
    boolean isEnabled();
    
    /**
     * 获取当前负载均衡策略
     * 
     * @return 策略名称
     */
    String getCurrentStrategy();
    
    /**
     * 获取可用节点数量
     * 
     * @return 可用节点数量
     */
    int getAvailableNodeCount();
    
    /**
     * 获取总节点数量
     * 
     * @return 总节点数量
     */
    int getTotalNodeCount();
} 