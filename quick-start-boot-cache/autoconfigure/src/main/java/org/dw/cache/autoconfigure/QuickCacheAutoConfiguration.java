package org.dw.cache.autoconfigure;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.MeterRegistry;

import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.CacheVersionService;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.autoconfigure.support.DefaultCacheFailureHandler;
import org.dw.cache.autoconfigure.support.JacksonCacheCodec;
import org.dw.cache.autoconfigure.support.LocalInvalidationSubscriber;
import org.dw.cache.autoconfigure.support.NoopCacheGuard;
import org.dw.cache.autoconfigure.support.QuickCacheMetricsListener;
import org.dw.cache.autoconfigure.support.SpringQuickCacheEventPublisher;
import org.dw.cache.core.CacheFailureTranslator;
import org.dw.cache.core.CacheInvocationPipeline;
import org.dw.cache.core.CacheOperationExecutor;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.CacheReadCoordinator;
import org.dw.cache.core.CacheRefreshCoordinator;
import org.dw.cache.core.CacheWriteCoordinator;
import org.dw.cache.core.DefaultQuickCacheGateway;
import org.dw.cache.core.SingleFlightService;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.dw.cache.core.support.NoopCacheVersionService;
import org.dw.cache.store.caffeine.CaffeineCacheStore;
import org.dw.cache.store.redisson.RedissonCacheInvalidationBus;
import org.dw.cache.store.redisson.RedissonCacheLockService;
import org.dw.cache.store.redisson.RedissonCacheStore;
import org.dw.cache.store.redisson.RedissonCacheVersionService;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

/**
 * QuickCache 自动装配。
 * <p>
 * 负责把缓存模块真正拼成一套可运行系统：
 * - 策略定义与解析
 * - codec、事件发布、失败处理
 * - 本地/远程 store、锁、失效广播、版本服务
 * - 读写协调器、刷新协调器、single-flight、编程式网关
 * - AOP 切面和注解校验
 */
@AutoConfiguration
@EnableConfigurationProperties(QuickCacheProperties.class)
@ConditionalOnProperty(prefix = "quick.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class QuickCacheAutoConfiguration {

    @Bean("quickCachePolicyDefinitions")
    @ConditionalOnMissingBean(name = "quickCachePolicyDefinitions")
    public Map<String, CachePolicyDefinition> quickCachePolicyDefinitions(QuickCacheProperties properties) {
        Map<String, CachePolicyDefinition> definitions = new LinkedHashMap<>();
        // 外部配置是可变的 Properties 结构，运行时统一先转成不可变策略定义对象再使用。
        properties.getPolicies().forEach((name, policy) -> definitions.put(name,
                CachePolicyDefinition.builder(name)
                        .timeToLive(policy.getTimeToLive())
                        .nullValueTimeToLive(policy.getNullValueTimeToLive())
                        .logicalExpireAfter(policy.getLogicalExpireAfter())
                        .refreshCooldown(policy.getRefreshCooldown())
                        .lockWaitTime(policy.getLockWaitTime())
                        .lockLeaseTime(policy.getLockLeaseTime())
                        .cacheNullValues(policy.isCacheNullValues())
                        .localEnabled(policy.isLocalEnabled())
                        .remoteEnabled(policy.isRemoteEnabled())
                        .distributedLockEnabled(policy.isDistributedLockEnabled())
                        .invalidationEnabled(policy.isInvalidationEnabled())
                        .versioningEnabled(policy.isVersioningEnabled())
                        .build()));
        return definitions;
    }

    @Bean
    @ConditionalOnMissingBean
    public CachePolicyResolver cachePolicyResolver(@Qualifier("quickCachePolicyDefinitions") Map<String, CachePolicyDefinition> definitions) {
        return new CachePolicyResolver(definitions);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheFailureTranslator cacheFailureTranslator() {
        return new CacheFailureTranslator();
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheMetadataResolver cacheMetadataResolver() {
        return new CacheMetadataResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public SpelValueEvaluator quickCacheSpelValueEvaluator() {
        return new SpelValueEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheCodec cacheCodec(ObjectProvider<ObjectMapper> objectMapperProvider) {
        // 优先复用容器里的统一 ObjectMapper；
        // 如果业务没有显式接入 JSON starter，也至少回退到一个默认 mapper 保证模块可启动。
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new);
        return new JacksonCacheCodec(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheEventPublisher quickCacheEventPublisher(ApplicationEventPublisher applicationEventPublisher) {
        return new SpringQuickCacheEventPublisher(applicationEventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheFailureHandler cacheFailureHandler(ApplicationEventPublisher applicationEventPublisher) {
        return new DefaultCacheFailureHandler(applicationEventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheGuard cacheGuard() {
        return new NoopCacheGuard();
    }

    @Bean("quickCacheRefreshExecutor")
    @ConditionalOnMissingBean(name = "quickCacheRefreshExecutor")
    public ScheduledExecutorService quickCacheRefreshExecutor(QuickCacheProperties properties) {
        // 后台刷新线程池与业务线程隔离，避免逻辑过期刷新抢占业务请求线程。
        return Executors.newScheduledThreadPool(Math.max(1, properties.getRefreshExecutorThreads()), runnable -> {
            Thread thread = new Thread(runnable, "quick-cache-refresh");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean(name = "localCacheStore")
    @ConditionalOnMissingBean(name = "localCacheStore")
    @ConditionalOnProperty(prefix = "quick.cache.providers.local", name = "type", havingValue = "caffeine", matchIfMissing = true)
    public CacheStore localCacheStore(QuickCacheProperties properties) {
        return new CaffeineCacheStore(properties.getProviders().getCaffeine().getMaximumSize(),
                properties.getProviders().getCaffeine().getExpireAfterWrite());
    }

    @Bean(name = "remoteCacheStore")
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(name = "remoteCacheStore")
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson", matchIfMissing = true)
    public CacheStore remoteCacheStore(RedissonClient redissonClient, CacheCodec cacheCodec) {
        return new RedissonCacheStore(redissonClient, cacheCodec);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson", matchIfMissing = true)
    public org.dw.cache.api.port.CacheLockService cacheLockService(RedissonClient redissonClient) {
        return new RedissonCacheLockService(redissonClient);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson", matchIfMissing = true)
    public CacheInvalidationBus cacheInvalidationBus(RedissonClient redissonClient, QuickCacheProperties properties) {
        return new RedissonCacheInvalidationBus(redissonClient, properties.getProviders().getRedisson().getInvalidationTopic());
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean
    public CacheVersionService cacheVersionService(RedissonClient redissonClient) {
        return new RedissonCacheVersionService(redissonClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheVersionService noopCacheVersionService() {
        // 即使未接入 Redis 或业务未启用版本化键，也提供一个 no-op 版本服务，避免上层写空判断。
        return new NoopCacheVersionService();
    }

    @Bean
    @ConditionalOnBean(name = {"localCacheStore", "cacheInvalidationBus"})
    @ConditionalOnMissingBean
    public LocalInvalidationSubscriber localInvalidationSubscriber(QuickCacheProperties properties,
                                                                   CacheInvalidationBus cacheInvalidationBus,
                                                                   @Qualifier("localCacheStore") CacheStore localCacheStore) {
        return new LocalInvalidationSubscriber(properties.getInstanceId(), cacheInvalidationBus, localCacheStore);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheReadCoordinator cacheReadCoordinator(@Qualifier("localCacheStore") org.springframework.beans.factory.ObjectProvider<CacheStore> localStore,
                                                     @Qualifier("remoteCacheStore") org.springframework.beans.factory.ObjectProvider<CacheStore> remoteStore,
                                                     org.springframework.beans.factory.ObjectProvider<org.dw.cache.api.port.CacheLockService> cacheLockService,
                                                     CacheFailureHandler cacheFailureHandler,
                                                     QuickCacheEventPublisher quickCacheEventPublisher,
                                                     CacheFailureTranslator cacheFailureTranslator) {
        return new CacheReadCoordinator(localStore.getIfAvailable(), remoteStore.getIfAvailable(), cacheLockService.getIfAvailable(),
                cacheFailureHandler, quickCacheEventPublisher, cacheFailureTranslator);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheWriteCoordinator cacheWriteCoordinator(@Qualifier("localCacheStore") org.springframework.beans.factory.ObjectProvider<CacheStore> localStore,
                                                       @Qualifier("remoteCacheStore") org.springframework.beans.factory.ObjectProvider<CacheStore> remoteStore,
                                                       org.springframework.beans.factory.ObjectProvider<CacheInvalidationBus> cacheInvalidationBus,
                                                       CacheFailureHandler cacheFailureHandler,
                                                       QuickCacheEventPublisher quickCacheEventPublisher,
                                                       CacheFailureTranslator cacheFailureTranslator,
                                                       QuickCacheProperties properties) {
        return new CacheWriteCoordinator(localStore.getIfAvailable(), remoteStore.getIfAvailable(), cacheInvalidationBus.getIfAvailable(),
                cacheFailureHandler, quickCacheEventPublisher, cacheFailureTranslator, properties.getInstanceId());
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheRefreshCoordinator cacheRefreshCoordinator(CacheFailureHandler cacheFailureHandler,
                                                           QuickCacheEventPublisher quickCacheEventPublisher,
                                                           CacheFailureTranslator cacheFailureTranslator,
                                                           @Qualifier("quickCacheRefreshExecutor") ScheduledExecutorService refreshExecutor,
                                                            org.springframework.beans.factory.ObjectProvider<org.dw.cache.api.port.CacheLockService> cacheLockService) {
        return new CacheRefreshCoordinator(cacheFailureHandler, quickCacheEventPublisher,
                cacheFailureTranslator, refreshExecutor, cacheLockService.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public SingleFlightService singleFlightService() {
        return new SingleFlightService();
    }

    @Bean
    @ConditionalOnMissingBean
    public DefaultQuickCacheGateway defaultQuickCacheGateway(CachePolicyResolver cachePolicyResolver,
                                                             CacheReadCoordinator cacheReadCoordinator,
                                                             CacheWriteCoordinator cacheWriteCoordinator,
                                                             CacheRefreshCoordinator cacheRefreshCoordinator,
                                                             SingleFlightService singleFlightService,
                                                             CacheVersionService cacheVersionService) {
        // 编程式网关是注解链路和手工调用链路共享的统一缓存出口。
        return new DefaultQuickCacheGateway(cachePolicyResolver, cacheReadCoordinator, cacheWriteCoordinator,
                cacheRefreshCoordinator, singleFlightService, cacheVersionService);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheGateway quickCacheGateway(DefaultQuickCacheGateway defaultQuickCacheGateway) {
        return defaultQuickCacheGateway;
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheInvocationPipeline cacheInvocationPipeline(DefaultQuickCacheGateway defaultQuickCacheGateway,
                                                           CacheReadCoordinator cacheReadCoordinator,
                                                           CachePolicyResolver cachePolicyResolver,
                                                           CacheRefreshCoordinator cacheRefreshCoordinator,
                                                           SingleFlightService singleFlightService,
                                                           CacheMetadataResolver cacheMetadataResolver,
                                                           SpelValueEvaluator quickCacheSpelValueEvaluator,
                                                           CacheGuard cacheGuard) {
        return new CacheInvocationPipeline(defaultQuickCacheGateway, cacheReadCoordinator, cachePolicyResolver,
                cacheRefreshCoordinator, singleFlightService,
                cacheMetadataResolver, quickCacheSpelValueEvaluator, cacheGuard);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheOperationExecutor cacheOperationExecutor(CacheInvocationPipeline cacheInvocationPipeline) {
        return new CacheOperationExecutor(cacheInvocationPipeline);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheAspect quickCacheAspect(CacheOperationExecutor cacheOperationExecutor) {
        return new QuickCacheAspect(cacheOperationExecutor);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheAnnotationValidator quickCacheAnnotationValidator(ConfigurableListableBeanFactory beanFactory,
                                                                       CacheMetadataResolver cacheMetadataResolver) {
        return new QuickCacheAnnotationValidator(beanFactory, cacheMetadataResolver);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean
    public QuickCacheMetricsListener quickCacheMetricsListener(MeterRegistry meterRegistry) {
        return new QuickCacheMetricsListener(meterRegistry);
    }
}
