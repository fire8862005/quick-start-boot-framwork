package org.dw.netty.loadbalancer.strategy.impl;

import java.util.Comparator;
import java.util.List;

import org.dw.netty.loadbalancer.LoadBalancer;
import org.dw.netty.loadbalancer.strategy.LoadBalancerStrategy;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 最少连接数负载均衡策略
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LeastConnectionsStrategy
 */
@Slf4j
@Component
public class LeastConnectionsStrategy implements LoadBalancerStrategy {
    
    @Override
    public LoadBalancer.Node selectNode(List<LoadBalancer.Node> nodes, LoadBalancer.LoadBalancerContext context) {
        if (nodes == null || nodes.isEmpty()) {
            log.warn("没有可用的节点");
            return null;
        }
        
        // 过滤出可用的节点
        List<LoadBalancer.Node> availableNodes = nodes.stream()
                .filter(LoadBalancer.Node::isAvailable)
                .toList();
        
        if (availableNodes.isEmpty()) {
            log.warn("没有可用的节点");
            return null;
        }
        
        // 选择连接数最少的节点
        LoadBalancer.Node selectedNode = availableNodes.stream()
                .min(Comparator.comparingInt(LoadBalancer.Node::getCurrentConnections))
                .orElse(null);
        
        if (selectedNode != null) {
            log.debug("最少连接数选择节点: {} (连接数: {})", 
                selectedNode.getId(), selectedNode.getCurrentConnections());
        }
        
        return selectedNode;
    }
    
    @Override
    public String getStrategyName() {
        return "LeastConnections";
    }
    
    @Override
    public String getStrategyDescription() {
        return "最少连接数策略：选择当前连接数最少的节点";
    }
    
    @Override
    public boolean supportsWeight() {
        return false;
    }
    
    @Override
    public boolean supportsSessionSticky() {
        return false;
    }
} 