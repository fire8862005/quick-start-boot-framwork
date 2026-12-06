package org.dw.cache.autoconfigure;

import java.time.Duration;

import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheRefreshWindow;
import org.dw.cache.api.port.LocalCacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.core.CacheChangeSignalHub;
import org.dw.cache.core.CacheFailureTranslator;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.CacheRemoteCapabilityDescriptor;
import org.dw.cache.reactive.DefaultQuickReactiveCacheGateway;
import org.dw.cache.reactive.QuickReactiveCacheGateway;
import org.dw.cache.reactive.ReactiveCacheInvalidationBus;
import org.dw.cache.reactive.ReactiveCacheLeaseService;
import org.dw.cache.reactive.ReactiveCacheStore;
import org.dw.cache.reactive.ReactiveRefreshCoordinator;
import org.dw.cache.reactive.ReactiveSingleFlight;
import org.dw.cache.store.redisson.RedissonReactiveCacheInvalidationBus;
import org.dw.cache.store.redisson.RedissonReactiveCacheLeaseService;
import org.dw.cache.store.redisson.RedissonReactiveCacheStore;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

/**
 * Reactor 响应式缓存自动装配（仅在类路径存在 Mono 与 reactive 模块时生效）。
 */
@AutoConfiguration(after = { QuickCacheCaffeineAutoConfiguration.class, QuickCacheRedissonAutoConfiguration.class,
        QuickCacheCoreAutoConfiguration.class }, before = QuickCacheAnnotationAutoConfiguration.class)
@ConditionalOnQuickCacheEnabled
@ConditionalOnClass({ Mono.class, QuickReactiveCacheGateway.class })
@EnableConfigurationProperties(QuickCacheProperties.class)
public class QuickCacheReactiveAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({ RedissonClient.class, RedissonReactiveCacheStore.class })
    static class RedissonReactiveStoreConfiguration {

        @Bean
        @ConditionalOnBean({ RedissonClient.class, CacheCodec.class })
        @ConditionalOnMissingBean(ReactiveCacheStore.class)
        @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
                matchIfMissing = true)
        public ReactiveCacheStore reactiveCacheStore(RedissonClient client, CacheCodec codec) {
            return new RedissonReactiveCacheStore(client, codec);
        }

        @Bean
        @ConditionalOnBean(RedissonClient.class)
        @ConditionalOnMissingBean(ReactiveCacheLeaseService.class)
        @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
                matchIfMissing = true)
        public ReactiveCacheLeaseService reactiveCacheLeaseService(RedissonClient client) {
            return new RedissonReactiveCacheLeaseService(client);
        }

        @Bean
        @ConditionalOnBean(RedissonClient.class)
        @ConditionalOnMissingBean(ReactiveCacheInvalidationBus.class)
        @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
                matchIfMissing = true)
        public ReactiveCacheInvalidationBus reactiveCacheInvalidationBus(RedissonClient client,
                QuickCacheProperties properties) {
            return new RedissonReactiveCacheInvalidationBus(client,
                    properties.getProviders().getRedisson().getInvalidationTopic());
        }

    }

    @Bean
    @ConditionalOnMissingBean
    public ReactiveSingleFlight reactiveSingleFlight(QuickCacheProperties properties) {
        int maximumInflight = properties.getPolicies()
            .values()
            .stream()
            .mapToInt(QuickCacheProperties.PolicyProperties::getMaximumInflight)
            .max()
            .orElse(10_000);
        Duration maximumTimeout = properties.getPolicies()
            .values()
            .stream()
            .map(QuickCacheProperties.PolicyProperties::getSingleFlightTimeout)
            .max(Duration::compareTo)
            .orElse(Duration.ofSeconds(30));
        return new ReactiveSingleFlight(maximumInflight, maximumTimeout);
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public ReactiveRefreshCoordinator reactiveRefreshCoordinator(CacheRefreshWindow window) {
        return new ReactiveRefreshCoordinator(window);
    }

    @Bean
    @ConditionalOnMissingBean(QuickReactiveCacheGateway.class)
    public QuickReactiveCacheGateway reactiveGateway(ObjectProvider<LocalCacheStore> local,
            ObjectProvider<ReactiveCacheStore> remote, ObjectProvider<ReactiveCacheLeaseService> leases,
            ObjectProvider<CacheInvalidationBus> bus, ObjectProvider<ReactiveCacheInvalidationBus> reactiveBus,
            CachePolicyResolver policies, ReactiveSingleFlight flights, QuickCacheProperties properties,
            ReactiveRefreshCoordinator refreshCoordinator, CacheChangeSignalHub changeSignals,
            CacheFailureHandler failures, QuickCacheEventPublisher events, CacheFailureTranslator translator) {
        return new DefaultQuickReactiveCacheGateway(local.getIfAvailable(), remote.getIfAvailable(),
                leases.getIfAvailable(), bus.getIfAvailable(), reactiveBus.getIfAvailable(), policies, flights,
                properties.getInstanceId(), refreshCoordinator, changeSignals, failures, events, translator);
    }

    @Bean
    public CacheRemoteCapabilityDescriptor reactiveRemoteCapabilityDescriptor(QuickReactiveCacheGateway gateway) {
        if (gateway instanceof DefaultQuickReactiveCacheGateway defaultGateway) {
            return new CacheRemoteCapabilityDescriptor("reactive", true, defaultGateway.hasRemoteStore(),
                    defaultGateway.hasInvalidationBus());
        }
        return new CacheRemoteCapabilityDescriptor("reactive", false, true, true);
    }

}
