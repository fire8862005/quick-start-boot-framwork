package org.dw.netty.core.config;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.loadbalancer.LoadBalancer;
import org.dw.netty.core.loadbalancer.health.HealthCheckService;
import org.dw.netty.core.loadbalancer.health.impl.DefaultHealthCheckService;
import org.dw.netty.core.loadbalancer.impl.DefaultLoadBalancer;
import org.dw.netty.core.loadbalancer.registry.NodeRegistry;
import org.dw.netty.core.loadbalancer.registry.StrategyRegistry;
import org.dw.netty.core.loadbalancer.registry.impl.DefaultNodeRegistry;
import org.dw.netty.core.loadbalancer.registry.impl.DefaultStrategyRegistry;
import org.dw.netty.core.loadbalancer.service.LoadBalancerService;
import org.dw.netty.core.loadbalancer.service.impl.DefaultLoadBalancerService;
import org.dw.netty.core.loadbalancer.strategy.LoadBalancerStrategy;
import org.dw.netty.core.loadbalancer.strategy.impl.LeastConnectionsStrategy;
import org.dw.netty.core.loadbalancer.strategy.impl.RandomStrategy;
import org.dw.netty.core.loadbalancer.strategy.impl.RoundRobinStrategy;
import org.dw.netty.core.loadbalancer.strategy.impl.WeightedRoundRobinStrategy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextRefreshedEvent;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 负载均衡自动配置
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoadBalancerAutoConfiguration
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "netty.load-balancer", name = "enabled", havingValue = "true", matchIfMissing = false)
public class LoadBalancerConfiguration {
    
    private final NettyProperties nettyProperties;
    
    /**
     * 节点注册表 Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public NodeRegistry nodeRegistry() {
        return new DefaultNodeRegistry();
    }
    
    /**
     * 轮询策略 Bean
     */
    @Bean
    @ConditionalOnMissingBean(name = "roundRobinStrategy")
    public LoadBalancerStrategy roundRobinStrategy() {
        return new RoundRobinStrategy();
    }
    
    /**
     * 随机策略 Bean
     */
    @Bean
    @ConditionalOnMissingBean(name = "randomStrategy")
    public LoadBalancerStrategy randomStrategy() {
        return new RandomStrategy();
    }
    
    /**
     * 最少连接数策略 Bean
     */
    @Bean
    @ConditionalOnMissingBean(name = "leastConnectionsStrategy")
    public LoadBalancerStrategy leastConnectionsStrategy() {
        return new LeastConnectionsStrategy();
    }
    
    /**
     * 加权轮询策略 Bean
     */
    @Bean
    @ConditionalOnMissingBean(name = "weightedRoundRobinStrategy")
    public LoadBalancerStrategy weightedRoundRobinStrategy() {
        return new WeightedRoundRobinStrategy();
    }
    
    /**
     * 策略注册表 Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public StrategyRegistry strategyRegistry(List<LoadBalancerStrategy> strategies) {
        DefaultStrategyRegistry registry = new DefaultStrategyRegistry();
        
        // 注册策略
        if (strategies != null) {
            for (LoadBalancerStrategy strategy : strategies) {
                registry.registerStrategy(strategy);
            }
        } else {
            log.warn("未找到负载均衡策略实现，将使用默认策略");
        }
        
        return registry;
    }
    
    /**
     * 负载均衡器 Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public LoadBalancer loadBalancer(NodeRegistry nodeRegistry, StrategyRegistry strategyRegistry) {
        return new DefaultLoadBalancer(nodeRegistry, strategyRegistry, nettyProperties);
    }
    
    /**
     * 健康检查服务 Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public HealthCheckService healthCheckService(NodeRegistry nodeRegistry) {
        return new DefaultHealthCheckService(nodeRegistry, nettyProperties);
    }

    /**
     * 负载均衡服务 Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public LoadBalancerService loadBalancerService(
            LoadBalancer loadBalancer,
            HealthCheckService healthCheckService,
            NodeRegistry nodeRegistry) {
        return new DefaultLoadBalancerService(loadBalancer, nettyProperties, healthCheckService, nodeRegistry);
    }
    
    /**
     * 负载均衡初始化器
     * 使用ApplicationListener在上下文刷新后初始化节点，避免循环依赖
     */
    @Bean
    public LoadBalancerInitializer loadBalancerInitializer(ObjectProvider<LoadBalancerService> loadBalancerServiceProvider) {
        return new LoadBalancerInitializer(nettyProperties, loadBalancerServiceProvider);
    }
    
    /**
     * 负载均衡健康检查定时任务配置
     * 替代原来在HealthChecker中的@Scheduled注解
     */
    @Slf4j
    @Configuration
    @RequiredArgsConstructor
    @ConditionalOnProperty(prefix = "netty.load-balancer.health-check", name = "enabled", havingValue = "true", matchIfMissing = true)
    public static class HealthCheckSchedulerConfiguration {
        
        // 使用构造函数注入
        private final HealthCheckService healthCheckService;
        private final NettyProperties nettyProperties;
        
        // 非注入字段，运行时创建
        private ScheduledExecutorService scheduler;
        
        @PostConstruct
        public void scheduleHealthCheck() {
            if (nettyProperties.getLoadBalancer().isEnabled() && nettyProperties.getLoadBalancer().getHealthCheck().isEnabled()) {
                int interval = nettyProperties.getLoadBalancer().getHealthCheck().getInterval();
                log.info("配置负载均衡健康检查定时任务，间隔: {}秒", interval);
                
                // 创建单线程调度器
                scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread thread = new Thread(r, "load-balancer-health-check");
                    thread.setDaemon(true);
                    return thread;
                });
                
                // 调度健康检查任务
                scheduler.scheduleWithFixedDelay(
                        healthCheckService::performHealthCheck,
                        0,
                        interval,
                        TimeUnit.SECONDS
                );
            }
        }
        
        @PreDestroy
        public void shutdown() {
            if (scheduler != null) {
                log.info("关闭负载均衡健康检查调度器");
                scheduler.shutdown();
                try {
                    if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                        scheduler.shutdownNow();
                    }
                } catch (InterruptedException e) {
                    scheduler.shutdownNow();
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
    
    /**
     * 负载均衡初始化器
     * 将初始化逻辑从配置类中分离，避免循环依赖
     */
    @Slf4j
    @RequiredArgsConstructor
    public static class LoadBalancerInitializer implements ApplicationListener<ContextRefreshedEvent> {
        
        private final NettyProperties nettyProperties;
        private final ObjectProvider<LoadBalancerService> loadBalancerServiceProvider;
        
        private boolean initialized = false;
        
        @Override
        public void onApplicationEvent(ContextRefreshedEvent event) {
            // 确保只初始化一次
            if (initialized) {
                return;
            }
            
            // 延迟获取LoadBalancerService，避免循环依赖
            LoadBalancerService loadBalancerService = loadBalancerServiceProvider.getIfAvailable();
            if (loadBalancerService == null) {
                log.warn("未找到LoadBalancerService实例，节点初始化将被跳过");
                return;
            }
            
            log.info("初始化负载均衡配置: 策略={}, 健康检查={}, 故障转移={}", 
                nettyProperties.getLoadBalancer().getStrategy(),
                nettyProperties.getLoadBalancer().getHealthCheck().isEnabled(),
                nettyProperties.getLoadBalancer().getFailover().isEnabled());
            
            // 初始化配置的节点
            if (nettyProperties.getLoadBalancer().getNodes() != null) {
                for (NettyProperties.LoadBalancerProperties.Node nodeConfig : nettyProperties.getLoadBalancer().getNodes()) {
                    if (nodeConfig.isEnabled()) {
                        loadBalancerService.addNode(
                                nodeConfig.getId(),
                                nodeConfig.getHost(),
                                nodeConfig.getPort(),
                                nodeConfig.getWeight(),
                                nodeConfig.getMaxConnections(),
                                nodeConfig.getTags()
                        );
                        log.info("初始化负载均衡节点: {} ({}:{})", 
                            nodeConfig.getId(), nodeConfig.getHost(), nodeConfig.getPort());
                    }
                }
            }
            
            log.info("负载均衡初始化完成，可用节点数: {}/{}", 
                loadBalancerService.getAvailableNodeCount(), 
                loadBalancerService.getTotalNodeCount());
            
            initialized = true;
        }
    }
} 