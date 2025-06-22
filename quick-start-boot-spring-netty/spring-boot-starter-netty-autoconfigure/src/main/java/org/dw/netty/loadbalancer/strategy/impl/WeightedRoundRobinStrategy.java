package org.dw.netty.loadbalancer.strategy.impl;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.netty.loadbalancer.LoadBalancer;
import org.dw.netty.loadbalancer.strategy.LoadBalancerStrategy;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 加权轮询负载均衡策略
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description WeightedRoundRobinStrategy
 */
@Slf4j
@Component
public class WeightedRoundRobinStrategy implements LoadBalancerStrategy {
    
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
        
        // 计算总权重
        int totalWeight = availableNodes.stream()
                .mapToInt(LoadBalancer.Node::getWeight)
                .sum();
        
        if (totalWeight <= 0) {
            log.warn("所有节点的权重都为0");
            return null;
        }
        
        // 加权轮询选择节点
        int currentWeight = counter.getAndIncrement() % totalWeight;
        LoadBalancer.Node selectedNode = null;
        
        for (LoadBalancer.Node node : availableNodes) {
            currentWeight -= node.getWeight();
            if (currentWeight < 0) {
                selectedNode = node;
                break;
            }
        }
        
        if (selectedNode != null) {
            log.debug("加权轮询选择节点: {} (权重: {})", 
                selectedNode.getId(), selectedNode.getWeight());
        }
        
        return selectedNode;
    }
    
    @Override
    public String getStrategyName() {
        return "WeightedRoundRobin";
    }
    
    @Override
    public String getStrategyDescription() {
        return "加权轮询策略：根据节点权重进行轮询选择";
    }
    
    @Override
    public boolean supportsWeight() {
        return true;
    }
    
    @Override
    public boolean supportsSessionSticky() {
        return false;
    }
} 