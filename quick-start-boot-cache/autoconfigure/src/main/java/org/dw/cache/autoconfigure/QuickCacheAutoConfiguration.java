package org.dw.cache.autoconfigure;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ExecutorService;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.MeterRegistry;

import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.AsyncCacheLeaseService;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheLeaseService;
import org.dw.cache.api.port.CacheRefreshWindow;
import org.dw.cache.api.port.LocalCacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.api.port.RemoteCacheStore;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.autoconfigure.support.DefaultCacheFailureHandler;
import org.dw.cache.autoconfigure.support.JacksonCacheCodec;
import org.dw.cache.autoconfigure.support.LocalInvalidationSubscriber;
import org.dw.cache.autoconfigure.support.NoopCacheGuard;
import org.dw.cache.autoconfigure.support.QuickCacheMetricsListener;
import org.dw.cache.autoconfigure.support.QuickCacheRuntimeMetrics;
import org.dw.cache.autoconfigure.support.SpringQuickCacheEventPublisher;
import org.dw.cache.core.AsyncCacheInvocationExecutor;
import org.dw.cache.core.AsyncCacheMutationCoordinator;
import org.dw.cache.core.AsyncCacheReadCoordinator;
import org.dw.cache.core.AsyncSingleFlight;
import org.dw.cache.core.CacheFailureTranslator;
import org.dw.cache.core.CacheChangeSignalHub;
import org.dw.cache.core.CacheInvocationAdapter;
import org.dw.cache.core.CacheLeaseCoordinator;
import org.dw.cache.core.CacheLoadExecutor;
import org.dw.cache.core.CacheOperationExecutor;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.CacheReadCoordinator;
import org.dw.cache.core.CacheRefreshCoordinator;
import org.dw.cache.core.CacheWriteCoordinator;
import org.dw.cache.core.DefaultQuickAsyncCacheGateway;
import org.dw.cache.core.DefaultQuickCacheGateway;
import org.dw.cache.core.SyncCacheInvocationExecutor;
import org.dw.cache.core.SyncSingleFlight;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.dw.cache.reactive.DefaultQuickReactiveCacheGateway;
import org.dw.cache.reactive.QuickReactiveCacheGateway;
import org.dw.cache.reactive.ReactiveCacheInvocationExecutor;
import org.dw.cache.reactive.ReactiveCacheLeaseService;
import org.dw.cache.reactive.ReactiveCacheStore;
import org.dw.cache.reactive.ReactiveSingleFlight;
import org.dw.cache.reactive.ReactiveRefreshCoordinator;
import org.dw.cache.store.caffeine.CaffeineCacheStore;
import org.dw.cache.store.caffeine.CaffeineRefreshWindow;
import org.dw.cache.store.redisson.RedissonAsyncCacheLeaseService;
import org.dw.cache.store.redisson.RedissonAsyncCacheStore;
import org.dw.cache.store.redisson.RedissonCacheInvalidationBus;
import org.dw.cache.store.redisson.RedissonCacheLeaseService;
import org.dw.cache.store.redisson.RedissonCacheStore;
import org.dw.cache.store.redisson.RedissonReactiveCacheLeaseService;
import org.dw.cache.store.redisson.RedissonReactiveCacheStore;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

import reactor.core.publisher.Mono;

/**
 * QuickCache 自动装配。
 */
@AutoConfiguration
@EnableConfigurationProperties(QuickCacheProperties.class)
@ConditionalOnProperty(prefix = "quick.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class QuickCacheAutoConfiguration {

    @Bean("quickCachePolicyDefinitions")
    @ConditionalOnMissingBean(name = "quickCachePolicyDefinitions")
    public Map<String, CachePolicyDefinition> policyDefinitions(QuickCacheProperties properties) {
        Map<String, CachePolicyDefinition> definitions = new LinkedHashMap<>();
        properties.getPolicies()
            .forEach((name, source) -> definitions.put(name,
                    CachePolicyDefinition.builder(name)
                        .timeToLive(source.getTimeToLive())
                        .nullValueTimeToLive(source.getNullValueTimeToLive())
                        .logicalExpireAfter(source.getLogicalExpireAfter())
                        .refreshCooldown(source.getRefreshCooldown())
                        .loadTimeout(source.getLoadTimeout())
                        .singleFlightTimeout(source.getSingleFlightTimeout())
                        .leaseTime(source.getLeaseTime())
                        .leaseRenewInterval(source.getLeaseRenewInterval())
                        .leaseAcquireTimeout(source.getLeaseAcquireTimeout())
                        .maximumInflight(source.getMaximumInflight())
                        .cacheNullValues(source.isCacheNullValues())
                        .localEnabled(source.isLocalEnabled())
                        .remoteEnabled(source.isRemoteEnabled())
                        .invalidationEnabled(source.isInvalidationEnabled())
                        .build()));
        return definitions;
    }

    @Bean
    @ConditionalOnMissingBean
    public CachePolicyResolver cachePolicyResolver(Map<String, CachePolicyDefinition> definitions) {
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
    public SpelValueEvaluator spelValueEvaluator() {
        return new SpelValueEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheGuard cacheGuard() {
        return new NoopCacheGuard();
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheCodec cacheCodec(ObjectProvider<ObjectMapper> provider) {
        return new JacksonCacheCodec(provider.getIfAvailable(ObjectMapper::new));
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheEventPublisher eventPublisher(ApplicationEventPublisher publisher) {
        return new SpringQuickCacheEventPublisher(publisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheFailureHandler failureHandler(ApplicationEventPublisher publisher) {
        return new DefaultCacheFailureHandler(publisher);
    }

    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    public ScheduledExecutorService quickCacheScheduler(QuickCacheProperties properties) {
        return Executors.newScheduledThreadPool(Math.max(1, properties.getRefreshExecutorThreads()), runnable -> {
            Thread thread = new Thread(runnable, "quick-cache-scheduler");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = "quickCacheLoadExecutorService")
    public ExecutorService quickCacheLoadExecutorService(QuickCacheProperties properties) {
        return Executors.newFixedThreadPool(Math.max(2, properties.getRefreshExecutorThreads()), runnable -> {
            Thread thread = new Thread(runnable, "quick-cache-loader");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheLoadExecutor cacheLoadExecutor(
            @Qualifier("quickCacheLoadExecutorService") ExecutorService quickCacheLoadExecutorService) {
        return new CacheLoadExecutor(quickCacheLoadExecutorService);
    }

    @Bean
    @ConditionalOnMissingBean(LocalCacheStore.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.local", name = "type", havingValue = "caffeine",
            matchIfMissing = true)
    public CaffeineCacheStore localCacheStore(QuickCacheProperties properties) {
        return new CaffeineCacheStore(properties.getProviders().getCaffeine().getMaximumSize(),
                properties.getProviders().getCaffeine().getExpireAfterWrite());
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(RemoteCacheStore.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.remote", name = "type", havingValue = "redisson",
            matchIfMissing = true)
    public RemoteCacheStore remoteCacheStore(RedissonClient client, CacheCodec codec) {
        return new RedissonCacheStore(client, codec);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(AsyncCacheStore.class)
    public AsyncCacheStore asyncCacheStore(RedissonClient client, CacheCodec codec) {
        return new RedissonAsyncCacheStore(client, codec);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(ReactiveCacheStore.class)
    public ReactiveCacheStore reactiveCacheStore(RedissonClient client, CacheCodec codec) {
        return new RedissonReactiveCacheStore(client, codec);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(CacheLeaseService.class)
    public CacheLeaseService cacheLeaseService(RedissonClient client) {
        return new RedissonCacheLeaseService(client);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(AsyncCacheLeaseService.class)
    public AsyncCacheLeaseService asyncCacheLeaseService(RedissonClient client) {
        return new RedissonAsyncCacheLeaseService(client);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean(ReactiveCacheLeaseService.class)
    public ReactiveCacheLeaseService reactiveCacheLeaseService(RedissonClient client) {
        return new RedissonReactiveCacheLeaseService(client);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean
    public CacheInvalidationBus invalidationBus(RedissonClient client, QuickCacheProperties properties) {
        return new RedissonCacheInvalidationBus(client, properties.getProviders().getRedisson().getInvalidationTopic());
    }

    @Bean
    @ConditionalOnBean({ LocalCacheStore.class, CacheInvalidationBus.class })
    @ConditionalOnMissingBean
    public LocalInvalidationSubscriber invalidationSubscriber(QuickCacheProperties properties, CacheInvalidationBus bus,
            LocalCacheStore localStore) {
        return new LocalInvalidationSubscriber(properties.getInstanceId(), bus, localStore);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheReadCoordinator cacheReadCoordinator(ObjectProvider<LocalCacheStore> local,
            ObjectProvider<RemoteCacheStore> remote, CacheFailureHandler failures, QuickCacheEventPublisher events,
            CacheFailureTranslator translator) {
        return new CacheReadCoordinator(local.getIfAvailable(), remote.getIfAvailable(), failures, events, translator);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheWriteCoordinator cacheWriteCoordinator(ObjectProvider<LocalCacheStore> local,
            ObjectProvider<RemoteCacheStore> remote, ObjectProvider<CacheInvalidationBus> bus,
            CacheFailureHandler failures, QuickCacheEventPublisher events, CacheFailureTranslator translator,
            QuickCacheProperties properties) {
        return new CacheWriteCoordinator(local.getIfAvailable(), remote.getIfAvailable(), bus.getIfAvailable(),
                failures, events, translator, properties.getInstanceId());
    }

    @Bean
    @ConditionalOnMissingBean
    public SyncSingleFlight syncSingleFlight(QuickCacheProperties properties) {
        return new SyncSingleFlight(maximumInflight(properties), maximumTimeout(properties));
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheLeaseCoordinator leaseCoordinator(ScheduledExecutorService scheduler) {
        return new CacheLeaseCoordinator(scheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheRefreshWindow cacheRefreshWindow(QuickCacheProperties properties) {
        return new CaffeineRefreshWindow(maximumInflight(properties));
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheRefreshCoordinator cacheRefreshCoordinator(CacheRefreshWindow window,
            ScheduledExecutorService scheduler) {
        return new CacheRefreshCoordinator(window, scheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheChangeSignalHub cacheChangeSignalHub(ObjectProvider<CacheInvalidationBus> bus,
            ScheduledExecutorService scheduler) {
        return new CacheChangeSignalHub(bus.getIfAvailable(NoopCacheInvalidationBus::new), scheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncSingleFlight asyncSingleFlight(QuickCacheProperties properties) {
        return new AsyncSingleFlight(maximumInflight(properties), maximumTimeout(properties));
    }

    @Bean
    @ConditionalOnMissingBean
    public ReactiveSingleFlight reactiveSingleFlight(QuickCacheProperties properties) {
        return new ReactiveSingleFlight(maximumInflight(properties), maximumTimeout(properties));
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnClass(Mono.class)
    @ConditionalOnMissingBean
    public ReactiveRefreshCoordinator reactiveRefreshCoordinator(CacheRefreshWindow window) {
        return new ReactiveRefreshCoordinator(window);
    }

    @Bean
    @ConditionalOnMissingBean
    public DefaultQuickCacheGateway defaultQuickCacheGateway(CacheReadCoordinator read, CacheWriteCoordinator write,
            CachePolicyResolver policies, SyncSingleFlight flights, ObjectProvider<CacheLeaseService> leases,
            CacheLeaseCoordinator leaseCoordinator, CacheRefreshCoordinator refreshCoordinator,
            CacheChangeSignalHub changeSignals, CacheLoadExecutor loadExecutor) {
        return new DefaultQuickCacheGateway(read, write, policies, flights, leases.getIfAvailable(), leaseCoordinator,
                refreshCoordinator, changeSignals, loadExecutor);
    }

    @Bean
    @ConditionalOnMissingBean(QuickCacheGateway.class)
    public QuickCacheGateway quickCacheGateway(DefaultQuickCacheGateway gateway) {
        return gateway;
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncCacheReadCoordinator asyncRead(ObjectProvider<LocalCacheStore> local,
            ObjectProvider<AsyncCacheStore> remote) {
        return new AsyncCacheReadCoordinator(local.getIfAvailable(), remote.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncCacheMutationCoordinator asyncMutation(ObjectProvider<LocalCacheStore> local,
            ObjectProvider<AsyncCacheStore> remote, ObjectProvider<CacheInvalidationBus> bus,
            QuickCacheProperties properties) {
        return new AsyncCacheMutationCoordinator(local.getIfAvailable(), remote.getIfAvailable(), bus.getIfAvailable(),
                properties.getInstanceId());
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickAsyncCacheGateway asyncGateway(AsyncCacheReadCoordinator read, AsyncCacheMutationCoordinator mutation,
            CachePolicyResolver policies, AsyncSingleFlight flights, ObjectProvider<AsyncCacheLeaseService> leases,
            ScheduledExecutorService scheduler, CacheRefreshCoordinator refreshCoordinator,
            CacheChangeSignalHub changeSignals) {
        return new DefaultQuickAsyncCacheGateway(read, mutation, policies, flights, leases.getIfAvailable(), scheduler,
                refreshCoordinator, changeSignals);
    }

    @Bean
    @ConditionalOnClass(Mono.class)
    @ConditionalOnMissingBean
    public DefaultQuickReactiveCacheGateway reactiveGateway(ObjectProvider<LocalCacheStore> local,
            ObjectProvider<ReactiveCacheStore> remote, ObjectProvider<ReactiveCacheLeaseService> leases,
            ObjectProvider<CacheInvalidationBus> bus, CachePolicyResolver policies, ReactiveSingleFlight flights,
            QuickCacheProperties properties, ReactiveRefreshCoordinator refreshCoordinator,
            CacheChangeSignalHub changeSignals) {
        return new DefaultQuickReactiveCacheGateway(local.getIfAvailable(), remote.getIfAvailable(),
                leases.getIfAvailable(), bus.getIfAvailable(), policies, flights, properties.getInstanceId(),
                refreshCoordinator, changeSignals);
    }

    @Bean
    @ConditionalOnMissingBean
    public SyncCacheInvocationExecutor syncAdapter(DefaultQuickCacheGateway gateway, CacheMetadataResolver metadata,
            SpelValueEvaluator evaluator, CacheGuard guard) {
        return new SyncCacheInvocationExecutor(gateway, metadata, evaluator, guard);
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncCacheInvocationExecutor asyncAdapter(DefaultQuickAsyncCacheGateway gateway,
            CacheMetadataResolver metadata, SpelValueEvaluator evaluator, CacheGuard guard) {
        return new AsyncCacheInvocationExecutor(gateway, metadata, evaluator, guard);
    }

    @Bean
    @ConditionalOnClass(Mono.class)
    @ConditionalOnMissingBean
    public ReactiveCacheInvocationExecutor reactiveAdapter(DefaultQuickReactiveCacheGateway gateway,
            CacheMetadataResolver metadata, SpelValueEvaluator evaluator) {
        return new ReactiveCacheInvocationExecutor(gateway, metadata, evaluator);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheOperationExecutor operationExecutor(List<CacheInvocationAdapter> adapters) {
        return new CacheOperationExecutor(adapters);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheAspect quickCacheAspect(CacheOperationExecutor executor) {
        return new QuickCacheAspect(executor);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheAnnotationValidator validator(ConfigurableListableBeanFactory beanFactory,
            CacheMetadataResolver metadata, SpelValueEvaluator evaluator, List<CacheInvocationAdapter> adapters) {
        return new QuickCacheAnnotationValidator(beanFactory, metadata, evaluator, adapters);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheConfigurationValidator configurationValidator(QuickCacheProperties properties,
            ObjectProvider<RedissonClient> client) {
        return new QuickCacheConfigurationValidator(properties, client);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean
    public QuickCacheMetricsListener metrics(MeterRegistry registry) {
        return new QuickCacheMetricsListener(registry);
    }

    @Bean
    @ConditionalOnBean({ MeterRegistry.class, CaffeineCacheStore.class })
    @ConditionalOnMissingBean
    public QuickCacheRuntimeMetrics runtimeMetrics(MeterRegistry registry, SyncSingleFlight sync,
            AsyncSingleFlight async, ReactiveSingleFlight reactive, CacheLeaseCoordinator leases,
            CacheRefreshCoordinator refresh, ReactiveRefreshCoordinator reactiveRefresh,
            CaffeineCacheStore localStore) {
        return new QuickCacheRuntimeMetrics(registry, sync, async, reactive, leases, refresh, reactiveRefresh,
                localStore);
    }

    private int maximumInflight(QuickCacheProperties properties) {
        return properties.getPolicies()
            .values()
            .stream()
            .mapToInt(QuickCacheProperties.PolicyProperties::getMaximumInflight)
            .max()
            .orElse(10_000);
    }

    private Duration maximumTimeout(QuickCacheProperties properties) {
        return properties.getPolicies()
            .values()
            .stream()
            .map(QuickCacheProperties.PolicyProperties::getSingleFlightTimeout)
            .max(Duration::compareTo)
            .orElse(Duration.ofSeconds(30));
    }

}
