package org.dw.netty.core.loadbalancer.registry.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.loadbalancer.registry.StrategyRegistry;
import org.dw.netty.core.loadbalancer.strategy.LoadBalancerStrategy;

import lombok.extern.slf4j.Slf4j;

/**
 * 默认策略注册表实现
 * 
 * @author praying
 * @date 2024/6/13
 * @description DefaultStrategyRegistry
 */
@Slf4j
public class DefaultStrategyRegistry implements StrategyRegistry {
    
    private final Map<String, LoadBalancerStrategy> strategies = new ConcurrentHashMap<>();
    
    @Override
    public void registerStrategy(LoadBalancerStrategy strategy) {
        if (strategy != null) {
            strategies.put(strategy.getStrategyName().toUpperCase(), strategy);
            log.info("注册负载均衡策略: {}", strategy.getStrategyName());
        }
    }
    
    @Override
    public LoadBalancerStrategy getStrategy(String strategyName) {
        if (strategyName == null) {
            return null;
        }
        
        String normalizedName = strategyName.toUpperCase();
        LoadBalancerStrategy strategy = strategies.get(normalizedName);
        
        // 尝试移除下划线后再查找
        if (strategy == null && normalizedName.contains("_")) {
            strategy = strategies.get(normalizedName.replace("_", ""));
        }
        
        return strategy;
    }
    
    @Override
    public LoadBalancerStrategy getStrategy(NettyProperties.LoadBalancerProperties.Strategy strategy) {
        if (strategy == null) {
            return null;
        }
        
        return getStrategy(strategy.name());
    }
    
    @Override
    public List<LoadBalancerStrategy> getAllStrategies() {
        return new ArrayList<>(strategies.values());
    }
} 