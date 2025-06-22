package org.dw.netty.loadbalancer.strategy.impl;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.netty.loadbalancer.LoadBalancer;
import org.dw.netty.loadbalancer.strategy.LoadBalancerStrategy;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 轮询负载均衡策略
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description RoundRobinStrategy
 */
@Slf4j
@Component
public class RoundRobinStrategy implements LoadBalancerStrategy {
    
    private final AtomicInteger counter = new AtomicInteger(0);
    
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
        
        // 轮询选择节点
        int index = counter.getAndIncrement() % availableNodes.size();
        LoadBalancer.Node selectedNode = availableNodes.get(index);
        
        log.debug("轮询选择节点: {} -> {}", index, selectedNode.getId());
        return selectedNode;
    }
    
    @Override
    public String getStrategyName() {
        return "RoundRobin";
    }
    
    @Override
    public String getStrategyDescription() {
        return "轮询策略：按顺序依次选择每个可用节点";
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