package org.dw.netty.core.config;

import java.util.UUID;

import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.common.support.NettyProperties.ConnectionProperties.ConnectionMode;
import org.dw.netty.common.support.NettyProperties.ConnectionProperties.StorageType;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionDirectory;
import org.dw.netty.core.management.CrossNodeMessageRouter;
import org.dw.netty.core.management.DefaultConnectionService;
import org.dw.netty.core.management.InMemoryConnectionAliasRegistry;
import org.dw.netty.core.management.InMemoryLocalChannelRegistry;
import org.dw.netty.core.management.LocalChannelRegistry;
import org.dw.netty.core.management.LocalConnectionDirectory;
import org.dw.netty.core.management.NoopCrossNodeMessageRouter;
import org.dw.netty.core.management.RedisConnectionAliasRegistry;
import org.dw.netty.core.management.RedisConnectionDirectory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * 连接管理配置类。
 * <p>
 * 当前连接层已拆分为：
 * - `LocalChannelRegistry`：本地 `connectionId -> Channel`
 * - `ConnectionDirectory`：连接目录查询
 * - `ConnectionAliasRegistry`：业务别名绑定
 * - `CrossNodeMessageRouter`：远端节点投递
 * - `DefaultConnectionService`：供上层组合使用的注册与消息服务
 *
 * @author praying
 * @date 2024/08/28
 */
@Slf4j
@Configuration
public class ConnectionConfiguration {

    /**
     * 解析并固定当前节点ID，避免各处各自生成造成不一致。
     */
    @Bean("nettyResolvedNodeId")
    public String nettyResolvedNodeId(NettyProperties nettyProperties) {
        String configuredNodeId = nettyProperties.getNodeId();
        if (configuredNodeId != null && !configuredNodeId.isBlank()) {
            return configuredNodeId;
        }

        String resolvedNodeId = "node-" + UUID.randomUUID().toString().substring(0, 8);
        nettyProperties.setNodeId(resolvedNodeId);
        log.info("未显式配置 netty.node-id，自动生成节点ID: {}", resolvedNodeId);
        return resolvedNodeId;
    }

    /**
     * 配置本地连接注册表。
     */
    @Bean
    @ConditionalOnMissingBean(LocalChannelRegistry.class)
    public LocalChannelRegistry localChannelRegistry() {
        log.info("配置本地连接注册表");
        return new InMemoryLocalChannelRegistry();
    }

    /**
     * 配置连接目录。
     */
    @Bean
    @ConditionalOnMissingBean(ConnectionDirectory.class)
    public ConnectionDirectory connectionDirectory(
            NettyProperties nettyProperties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            @Qualifier("nettyResolvedNodeId") String nodeId) {

        ConnectionMode connectionMode = nettyProperties.getConnection().getMode();
        StorageType storageType = nettyProperties.getConnection().getStorageType();
        if (connectionMode == ConnectionMode.DISTRIBUTED && storageType == StorageType.REDIS) {
            StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
            if (redisTemplate != null) {
                log.info("配置 Redis 连接目录");
                return new RedisConnectionDirectory(redisTemplate);
            }
            // 允许分布式配置缺少 Redis 时回退，保证本地开发环境仍能启动。
            log.warn("连接目录期望使用 Redis，但未找到 StringRedisTemplate，回退到本地目录实现");
        }

        log.info("配置本地连接目录");
        return new LocalConnectionDirectory(nodeId);
    }

    /**
     * 配置供上层直接使用的组合式连接服务。
     */
    @Bean
    @ConditionalOnMissingBean(DefaultConnectionService.class)
    public DefaultConnectionService defaultConnectionService(
            @Qualifier("nettyResolvedNodeId") String nodeId,
            LocalChannelRegistry localChannelRegistry,
            ConnectionDirectory connectionDirectory,
            CrossNodeMessageRouter crossNodeMessageRouter,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            org.dw.netty.core.handle.in.NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        log.info("配置组合式连接服务");
        return new DefaultConnectionService(
                nodeId,
                localChannelRegistry,
                connectionDirectory,
                crossNodeMessageRouter,
                nettyRuntimeMetricsRecorder);
    }

    /**
     * 配置连接别名注册表。
     */
    @Bean
    @ConditionalOnMissingBean(ConnectionAliasRegistry.class)
    public ConnectionAliasRegistry connectionAliasRegistry(
            NettyProperties nettyProperties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider) {

        ConnectionMode connectionMode = nettyProperties.getConnection().getMode();
        StorageType storageType = nettyProperties.getConnection().getStorageType();
        if (connectionMode == ConnectionMode.DISTRIBUTED && storageType == StorageType.REDIS) {
            StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
            if (redisTemplate != null) {
                log.info("配置 Redis 连接别名注册表");
                return new RedisConnectionAliasRegistry(redisTemplate);
            }
            log.warn("连接别名注册表期望使用 Redis，但未找到 StringRedisTemplate，回退到内存实现");
        }

        log.info("配置内存连接别名注册表");
        return new InMemoryConnectionAliasRegistry();
    }

    /**
     * 配置跨节点消息路由器。
     */
    @Bean
    @ConditionalOnMissingBean(CrossNodeMessageRouter.class)
    public CrossNodeMessageRouter crossNodeMessageRouter() {
        // 默认 no-op，意味着单节点场景不需要额外远程路由实现也能跑通。
        log.info("配置默认跨节点消息路由器 (no-op)");
        return new NoopCrossNodeMessageRouter();
    }
}
