package org.dw.netty.loadbalancer.strategy.impl;

import java.util.List;
import java.util.Random;

import org.dw.netty.loadbalancer.LoadBalancer;
import org.dw.netty.loadbalancer.strategy.LoadBalancerStrategy;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 随机负载均衡策略
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description RandomStrategy
 */
@Slf4j
@Component
public class RandomStrategy implements LoadBalancerStrategy {
    
    private final Random random = new Random();
    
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
        
        // 随机选择节点
        int index = random.nextInt(availableNodes.size());
        LoadBalancer.Node selectedNode = availableNodes.get(index);
        
        log.debug("随机选择节点: {} -> {}", index, selectedNode.getId());
        return selectedNode;
    }
    
    @Override
    public String getStrategyName() {
        return "Random";
    }
    
    @Override
    public String getStrategyDescription() {
        return "随机策略：从可用节点中随机选择一个";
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