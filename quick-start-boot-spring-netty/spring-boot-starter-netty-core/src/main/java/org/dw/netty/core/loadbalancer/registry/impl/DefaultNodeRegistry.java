package org.dw.netty.core.loadbalancer.registry.impl;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.dw.netty.core.loadbalancer.LoadBalancer.Node;
import org.dw.netty.core.loadbalancer.impl.DefaultLoadBalancer.LoadBalancerNode;
import org.dw.netty.core.loadbalancer.registry.NodeRegistry;

import lombok.extern.slf4j.Slf4j;

/**
 * 默认节点注册表实现
 * 
 * @author praying
 * @date 2024/6/13
 * @description DefaultNodeRegistry
 */
@Slf4j
public class DefaultNodeRegistry implements NodeRegistry {
    
    private final Map<String, LoadBalancerNode> nodes = new ConcurrentHashMap<>();
    
    @Override
    public void registerNode(Node node) {
        if (node instanceof LoadBalancerNode) {
            nodes.put(node.getId(), (LoadBalancerNode) node);
            log.info("注册负载均衡节点: {}", node.getId());
        } else {
            log.warn("不支持的节点类型: {}", node.getClass().getSimpleName());
        }
    }
    
    @Override
    public void unregisterNode(String nodeId) {
        LoadBalancerNode removed = nodes.remove(nodeId);
        if (removed != null) {
            log.info("注销负载均衡节点: {}", nodeId);
        }
    }
    
    @Override
    public Node getNode(String nodeId) {
        return nodes.get(nodeId);
    }
    
    @Override
    public List<Node> getAllNodes() {
        return List.copyOf(nodes.values());
    }
    
    @Override
    public List<Node> getAvailableNodes() {
        return nodes.values().stream()
                .filter(LoadBalancerNode::isAvailable)
                .collect(Collectors.toList());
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
    public void updateNodeWeight(String nodeId, int weight) {
        LoadBalancerNode node = nodes.get(nodeId);
        if (node != null) {
            node.setWeight(weight);
            log.info("更新节点权重: {} -> {}", nodeId, weight);
        }
    }
    
    @Override
    public void updateNodeMaxConnections(String nodeId, int maxConnections) {
        LoadBalancerNode node = nodes.get(nodeId);
        if (node != null) {
            node.setMaxConnections(maxConnections);
            log.info("更新节点最大连接数: {} -> {}", nodeId, maxConnections);
        }
    }
    
    @Override
    public void updateNodeTags(String nodeId, List<String> tags) {
        LoadBalancerNode node = nodes.get(nodeId);
        if (node != null) {
            node.setTags(tags);
            log.info("更新节点标签: {} -> {}", nodeId, tags);
        }
    }
    
    @Override
    public boolean isNodeAvailable(String nodeId) {
        LoadBalancerNode node = nodes.get(nodeId);
        return node != null && node.isAvailable();
    }
} 