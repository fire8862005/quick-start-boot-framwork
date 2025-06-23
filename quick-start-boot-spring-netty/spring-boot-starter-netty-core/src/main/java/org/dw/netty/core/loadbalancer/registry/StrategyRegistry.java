package org.dw.netty.core.loadbalancer.registry;

import java.util.List;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.loadbalancer.strategy.LoadBalancerStrategy;

/**
 * 策略注册表接口，负责管理负载均衡策略
 * 
 * @author praying
 * @date 2024/6/13
 * @description StrategyRegistry
 */
public interface StrategyRegistry {
    
    /**
     * 注册策略
     * 
     * @param strategy 策略
     */
    void registerStrategy(LoadBalancerStrategy strategy);
    
    /**
     * 获取策略
     * 
     * @param strategyName 策略名称
     * @return 策略
     */
    LoadBalancerStrategy getStrategy(String strategyName);
    
    /**
     * 获取策略
     * 
     * @param strategy 策略枚举
     * @return 策略
     */
    LoadBalancerStrategy getStrategy(NettyProperties.LoadBalancerProperties.Strategy strategy);
    
    /**
     * 获取所有策略
     * 
     * @return 所有策略列表
     */
    List<LoadBalancerStrategy> getAllStrategies();
} 