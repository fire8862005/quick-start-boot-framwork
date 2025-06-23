package org.dw.netty.core.loadbalancer.registry;

import java.util.List;

import org.dw.netty.core.loadbalancer.LoadBalancer.Node;

/**
 * 节点注册表接口，负责管理负载均衡节点
 * 
 * @author praying
 * @date 2024/6/13
 * @description NodeRegistry
 */
public interface NodeRegistry {
    
    /**
     * 注册节点
     * 
     * @param node 节点
     */
    void registerNode(Node node);
    
    /**
     * 注销节点
     * 
     * @param nodeId 节点ID
     */
    void unregisterNode(String nodeId);
    
    /**
     * 获取节点
     * 
     * @param nodeId 节点ID
     * @return 节点
     */
    Node getNode(String nodeId);
    
    /**
     * 获取所有节点
     * 
     * @return 所有节点列表
     */
    List<Node> getAllNodes();
    
    /**
     * 获取所有可用节点
     * 
     * @return 可用节点列表
     */
    List<Node> getAvailableNodes();
    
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
} 