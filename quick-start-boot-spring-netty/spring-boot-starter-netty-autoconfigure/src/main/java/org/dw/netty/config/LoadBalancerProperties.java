package org.dw.netty.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * 负载均衡配置属性
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoadBalancerProperties
 */
@Data
@ConfigurationProperties(prefix = "netty.load-balancer")
public class LoadBalancerProperties {
    
    /**
     * 是否启用负载均衡
     */
    private boolean enabled = false;
    
    /**
     * 负载均衡策略
     */
    private Strategy strategy = Strategy.ROUND_ROBIN;
    
    /**
     * 集群节点列表
     */
    private List<Node> nodes;
    
    /**
     * 健康检查配置
     */
    private HealthCheck healthCheck = new HealthCheck();
    
    /**
     * 故障转移配置
     */
    private Failover failover = new Failover();
    
    /**
     * 负载均衡策略枚举
     */
    public enum Strategy {
        /**
         * 轮询策略
         */
        ROUND_ROBIN,
        /**
         * 随机策略
         */
        RANDOM,
        /**
         * 最少连接数策略
         */
        LEAST_CONNECTIONS,
        /**
         * 加权轮询策略
         */
        WEIGHTED_ROUND_ROBIN,
        /**
         * 一致性哈希策略
         */
        CONSISTENT_HASH,
        /**
         * 响应时间策略
         */
        RESPONSE_TIME
    }
    
    /**
     * 集群节点配置
     */
    @Data
    public static class Node {
        /**
         * 节点ID
         */
        private String id;
        
        /**
         * 节点地址
         */
        private String host;
        
        /**
         * 节点端口
         */
        private int port;
        
        /**
         * 节点权重
         */
        private int weight = 1;
        
        /**
         * 是否启用
         */
        private boolean enabled = true;
        
        /**
         * 最大连接数
         */
        private int maxConnections = 1000;
        
        /**
         * 健康检查URL
         */
        private String healthCheckUrl;
        
        /**
         * 节点标签
         */
        private List<String> tags;
    }
    
    /**
     * 健康检查配置
     */
    @Data
    public static class HealthCheck {
        /**
         * 是否启用健康检查
         */
        private boolean enabled = true;
        
        /**
         * 健康检查间隔（秒）
         */
        private int interval = 30;
        
        /**
         * 健康检查超时时间（秒）
         */
        private int timeout = 5;
        
        /**
         * 失败阈值
         */
        private int failureThreshold = 3;
        
        /**
         * 成功阈值
         */
        private int successThreshold = 2;
        
        /**
         * 健康检查路径
         */
        private String path = "/health";
    }
    
    /**
     * 故障转移配置
     */
    @Data
    public static class Failover {
        /**
         * 是否启用故障转移
         */
        private boolean enabled = true;
        
        /**
         * 故障转移策略
         */
        private Strategy strategy = Strategy.ROUND_ROBIN;
        
        /**
         * 最大重试次数
         */
        private int maxRetries = 3;
        
        /**
         * 重试间隔（毫秒）
         */
        private long retryInterval = 1000;
    }
} 