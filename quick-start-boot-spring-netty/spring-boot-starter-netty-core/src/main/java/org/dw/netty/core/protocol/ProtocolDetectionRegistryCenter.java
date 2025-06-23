package org.dw.netty.core.protocol;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.dw.netty.common.protocol.ProtocolDetectionStrategy;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 协议检测策略注册中心
 * <p>
 * 负责管理所有协议检测策略，提供统一的注册和查询接口。
 * 确保每种策略只被注册一次，并按优先级排序。
 *
 * @author praying
 * @date 2024/07/30
 */
@Slf4j
@Component
public class ProtocolDetectionRegistryCenter  implements ApplicationContextAware, InitializingBean {

    // 存储所有注册的策略
    private final Map<Class<?>, ProtocolDetectionStrategy> strategyMap = new ConcurrentHashMap<>();
    
    // 排序后的策略列表，用于执行检测
    private volatile List<ProtocolDetectionStrategy> orderedStrategies = new ArrayList<>();

    private ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }


    /**
     * 初始化方法，负责发现和注册所有策略
     * <p>
     * 集中注册策略的唯一入口，避免多处重复注册
     */
    @Override
    public void afterPropertiesSet() {
        // 1. 发现并注册直接实现的策略
        discoverDirectStrategies();
        
        // 2. 重新构建排序列表
        rebuildOrderedStrategies();
        
        // 3. 输出已注册策略信息
        logRegisteredStrategies();
    }
    
    /**
     * 发现直接实现ProtocolDetectionStrategy的策略
     */
    private void discoverDirectStrategies() {
        // 获取所有实现了ProtocolDetectionStrategy的Bean
        String[] beanNames = applicationContext.getBeanNamesForType(ProtocolDetectionStrategy.class);
        int count = 0;
        
        for (String beanName : beanNames) {
            ProtocolDetectionStrategy strategy = 
                    (ProtocolDetectionStrategy) applicationContext.getBean(beanName);

            // 注册策略
            if (addStrategyToMap(strategy)) {
                count++;
            }
        }
        
        if (count > 0) {
            log.info("已发现{}个直接实现的协议检测策略", count);
        }
    }
    
    /**
     * 直接将策略添加到映射中
     * <p>
     * 这是内部方法，不通过公共接口，避免重复注册
     * 
     * @param strategy 要添加的策略
     * @return 如果成功添加返回true，否则返回false
     */
    private boolean addStrategyToMap(ProtocolDetectionStrategy strategy) {
        Class<?> strategyType = strategy.getClass();
        if (strategyMap.containsKey(strategyType)) {
            log.debug("策略{}已存在，跳过注册", strategy.getName());
            return false;
        }
        
        // 存储策略
        strategyMap.put(strategyType, strategy);
        
        // 获取并记录策略名称和优先级（仅用于日志）
        String strategyName = strategy.getName();
        int order = strategy.getOrder();
        log.debug("已添加策略: {} (优先级: {})", strategyName, order);
        
        return true;
    }

    /**
     * 注册协议检测策略（公开API）
     * <p>
     * 提供给ProtocolDetectionStrategyFactory使用
     *
     * @param strategy 要注册的策略
     * @return 如果是新策略返回true，如果是替换已有策略返回false
     */
    public boolean registerStrategy(ProtocolDetectionStrategy strategy) {
        boolean result = addStrategyToMap(strategy);

        // 如果成功添加，重建排序列表
        if (result) {
            rebuildOrderedStrategies();
        }

        return result;
    }

    /**
     * 获取策略的显示名称
     */
    private String getStrategyName(ProtocolDetectionStrategy strategy) {
        return strategy.getName();
    }
    
    /**
     * 重建排序策略列表
     */
    private synchronized void rebuildOrderedStrategies() {
        List<ProtocolDetectionStrategy> strategies = new ArrayList<>(strategyMap.values());
        
        // 使用自定义比较器排序
        strategies.sort(new ProtocolDetectionStrategyComparator());
        
        // 更新排序后的列表
        this.orderedStrategies = strategies;
        
        log.debug("已重建协议检测策略列表，共{}个策略", strategies.size());
    }
    
    /**
     * 获取策略的优先级
     */
    private int getStrategyOrder(ProtocolDetectionStrategy strategy) {
        // 1. 直接获取策略的优先级
        int strategyOrder = strategy.getOrder();
        if (strategyOrder != Integer.MAX_VALUE) {
            return strategyOrder;
        }
        
        // 2. 检查策略类上的@Order注解
        Order orderAnnotation = strategy.getClass().getAnnotation(Order.class);
        if (orderAnnotation != null) {
            return orderAnnotation.value();
        }
        return strategyOrder;
    }

    /**
     * 协议检测策略比较器
     * <p>
     * 用于按优先级排序策略
     */
    private class ProtocolDetectionStrategyComparator implements Comparator<ProtocolDetectionStrategy> {
        @Override
        public int compare(ProtocolDetectionStrategy s1, ProtocolDetectionStrategy s2) {
            int order1 = getStrategyOrder(s1);
            int order2 = getStrategyOrder(s2);
            return Integer.compare(order1, order2);
        }
    }
    
    /**
     * 列出所有已注册的策略名称
     */
    public List<String> listRegisteredStrategies() {
        return orderedStrategies.stream()
                .map(ProtocolDetectionStrategy::getName)
                .collect(Collectors.toList());
    }
    
    /**
     * 输出已注册策略信息
     */
    private void logRegisteredStrategies() {
        if (orderedStrategies.isEmpty()) {
            log.warn("没有注册任何协议检测策略");
            return;
        }
        
        StringBuilder sb = new StringBuilder("已注册的协议检测策略（按优先级排序）：\n");
        for (int i = 0; i < orderedStrategies.size(); i++) {
            ProtocolDetectionStrategy strategy = orderedStrategies.get(i);
            String name = strategy.getName();
            int order = strategy.getOrder();
            sb.append(String.format("%d. %s (优先级: %d)\n", i + 1, name, order));
        }
        
        log.info(sb.toString());
    }
    
    /**
     * 获取所有已注册的策略（按优先级排序）
     */
    public List<ProtocolDetectionStrategy> getStrategies() {
        return orderedStrategies;
    }
} 