package org.dw.netty.config;

import org.dw.netty.loadbalancer.LoadBalancer;
import org.dw.netty.loadbalancer.impl.DefaultLoadBalancer;
import org.dw.netty.service.LoadBalancerService;
import org.dw.netty.service.impl.LoadBalancerServiceImpl;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import jakarta.annotation.PostConstruct;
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
@EnableScheduling
@EnableConfigurationProperties(LoadBalancerProperties.class)
@ConditionalOnProperty(prefix = "netty.load-balancer", name = "enabled", havingValue = "true", matchIfMissing = false)
public class LoadBalancerAutoConfiguration {
    
    private final LoadBalancerProperties properties;
    private final LoadBalancerService loadBalancerService;
    
    @PostConstruct
    public void init() {
        log.info("初始化负载均衡配置: 策略={}, 健康检查={}, 故障转移={}", 
            properties.getStrategy(),
            properties.getHealthCheck().isEnabled(),
            properties.getFailover().isEnabled());
        
        // 初始化配置的节点
        if (properties.getNodes() != null) {
            for (LoadBalancerProperties.Node nodeConfig : properties.getNodes()) {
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
    }
    
    /**
     * 负载均衡器 Bean
     */
    @Bean
    public LoadBalancer loadBalancer(LoadBalancerProperties properties) {
        return new DefaultLoadBalancer(properties);
    }
    
    /**
     * 负载均衡服务 Bean
     */
    @Bean
    public LoadBalancerService loadBalancerService(LoadBalancer loadBalancer, 
                                                   LoadBalancerProperties properties) {
        return new LoadBalancerServiceImpl(loadBalancer, properties, null);
    }
} 