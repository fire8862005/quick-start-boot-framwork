package org.dw.netty.core.config;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.management.DistributedConnectionManager;
import org.dw.netty.core.management.LocalDistributedConnectionManager;
import org.dw.netty.core.management.RedisDistributedConnectionManager;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * 连接管理配置类
 * <p>
 * 提供连接管理相关组件的配置，根据配置属性选择合适的实现。
 *
 * @author praying
 * @date 2024/08/28
 */
@Slf4j
@Configuration
public class ConnectionConfiguration {

    /**
     * 配置本地分布式连接管理器
     * <p>
     * 在以下情况使用:
     * 1. 当连接管理模式为DISTRIBUTED且存储类型为LOCAL时
     * 2. 当连接管理模式为DISTRIBUTED但没有指定存储类型时
     * 3. 当需要分布式连接管理器但没有其他实现可用时
     * 
     * @param nettyProperties Netty配置属性
     * @return 本地分布式连接管理器
     */
    @Bean
    @Primary
    @ConditionalOnProperty(name = {
        "netty.connection.mode",
        "netty.connection.storage-type"
    }, havingValue = "DISTRIBUTED,LOCAL", matchIfMissing = true)
    public DistributedConnectionManager localDistributedConnectionManager(NettyProperties nettyProperties) {
        log.info("配置本地分布式连接管理器 (DISTRIBUTED模式, LOCAL存储)");
        return new LocalDistributedConnectionManager(nettyProperties.getNodeId());
    }
    
    /**
     * 配置默认分布式连接管理器
     * <p>
     * 当连接管理模式为DISTRIBUTED但未指定存储类型时使用
     * 
     * @param nettyProperties Netty配置属性
     * @return 本地分布式连接管理器
     */
    @Bean
    @ConditionalOnMissingBean(DistributedConnectionManager.class)
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "DISTRIBUTED")
    public DistributedConnectionManager defaultDistributedConnectionManager(NettyProperties nettyProperties) {
        log.info("配置默认分布式连接管理器 (DISTRIBUTED模式, 未指定存储类型)");
        return new LocalDistributedConnectionManager(nettyProperties.getNodeId());
    }
    
    /**
     * Redis分布式连接管理器配置
     */
    @Configuration
    @ConditionalOnClass(StringRedisTemplate.class)
    @ConditionalOnProperty(name = "netty.connection.mode", havingValue = "DISTRIBUTED")
    static class RedisConnectionConfiguration {
        
        /**
         * 配置Redis分布式连接管理器
         * <p>
         * 当以下条件同时满足时创建:
         * 1. StringRedisTemplate Bean可用
         * 2. 存储类型为REDIS
         * 
         * @param nettyProperties Netty配置属性
         * @param redisTemplate Redis模板
         * @return Redis分布式连接管理器
         */
        @Bean
        @ConditionalOnBean(RedisTemplate.class)
        @ConditionalOnProperty(name = "netty.connection.storage-type", havingValue = "REDIS")
        public DistributedConnectionManager redisDistributedConnectionManager(
                NettyProperties nettyProperties,
                StringRedisTemplate redisTemplate) {
            
            log.info("配置Redis分布式连接管理器 (DISTRIBUTED模式, REDIS存储)");
            return new RedisDistributedConnectionManager(redisTemplate, nettyProperties.getNodeId());
        }
    }
} 