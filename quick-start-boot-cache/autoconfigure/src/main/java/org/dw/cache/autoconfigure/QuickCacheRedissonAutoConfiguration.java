package org.dw.cache.autoconfigure;

import org.dw.cache.api.port.AsyncCacheLeaseService;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheLeaseService;
import org.dw.cache.api.port.RemoteCacheStore;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.store.redisson.RedissonAsyncCacheLeaseService;
import org.dw.cache.store.redisson.RedissonAsyncCacheStore;
import org.dw.cache.store.redisson.RedissonCacheInvalidationBus;
import org.dw.cache.store.redisson.RedissonCacheLeaseService;
import org.dw.cache.store.redisson.RedissonCacheStore;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Redisson 远程缓存存储、分布式租约与失效广播自动装配（同步与异步）。
 */
@AutoConfiguration(
        afterName = { "org.redisson.spring.starter.RedissonAutoConfigurationV2",
                "org.redisson.spring.starter.RedissonAutoConfiguration" },
        after = { QuickCacheCodecAutoConfiguration.class, QuickCacheCaffeineAutoConfiguration.class },
        before = QuickCacheCoreAutoConfiguration.class)
@ConditionalOnQuickCacheEnabled
@ConditionalOnClass({ RedissonClient.class, RedissonCacheStore.class })
@EnableConfigurationProperties(QuickCacheProperties.class)
public class QuickCacheRedissonAutoConfiguration {

    @Bean
    @ConditionalOnBean({ RedissonClient.class, CacheCodec.class })
    @ConditionalOnMissingBean(RemoteCacheStore.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
            matchIfMissing = true)
    public RemoteCacheStore remoteCacheStore(RedissonClient client, CacheCodec codec) {
        return new RedissonCacheStore(client, codec);
    }

    @Bean
    @ConditionalOnBean({ RedissonClient.class, CacheCodec.class })
    @ConditionalOnMissingBean(AsyncCacheStore.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
            matchIfMissing = true)
    public AsyncCacheStore asyncCacheStore(RedissonClient client, CacheCodec codec) {
        return new RedissonAsyncCacheStore(client, codec);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(CacheLeaseService.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
            matchIfMissing = true)
    public CacheLeaseService cacheLeaseService(RedissonClient client) {
        return new RedissonCacheLeaseService(client);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(AsyncCacheLeaseService.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
            matchIfMissing = true)
    public AsyncCacheLeaseService asyncCacheLeaseService(RedissonClient client) {
        return new RedissonAsyncCacheLeaseService(client);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(CacheInvalidationBus.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
            matchIfMissing = true)
    public CacheInvalidationBus invalidationBus(RedissonClient client, QuickCacheProperties properties) {
        return new RedissonCacheInvalidationBus(client, properties.getProviders().getRedisson().getInvalidationTopic());
    }

}
