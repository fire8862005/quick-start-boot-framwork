package org.dw.netty.core.loadbalancer.strategy;

import java.util.List;

import org.dw.netty.core.loadbalancer.LoadBalancer;

/**
 * 负载均衡策略接口
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoadBalancerStrategy
 */
public interface LoadBalancerStrategy {
    
    /**
     * 选择下一个节点
     * 
     * @param nodes 可用节点列表
     * @param context 负载均衡上下文
     * @return 选中的节点
     */
    LoadBalancer.Node selectNode(List<LoadBalancer.Node> nodes, LoadBalancer.LoadBalancerContext context);
    
    /**
     * 获取策略名称
     * 
     * @return 策略名称
     */
    String getStrategyName();
    
    /**
     * 获取策略描述
     * 
     * @return 策略描述
     */
    String getStrategyDescription();
    
    /**
     * 是否支持权重
     * 
     * @return 是否支持权重
     */
    default boolean supportsWeight() {
        return false;
    }
    
    /**
     * 是否支持会话粘性
     * 
     * @return 是否支持会话粘性
     */
    default boolean supportsSessionSticky() {
        return false;
    }
    
    /**
     * 是否支持故障转移
     * 
     * @return 是否支持故障转移
     */
    default boolean supportsFailover() {
        return true;
    }
} 