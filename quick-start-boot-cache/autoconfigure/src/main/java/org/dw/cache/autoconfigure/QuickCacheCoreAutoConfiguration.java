package org.dw.cache.autoconfigure;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.port.AsyncCacheLeaseService;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheLeaseService;
import org.dw.cache.api.port.CacheRefreshWindow;
import org.dw.cache.api.port.LocalCacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.api.port.RemoteCacheStore;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.autoconfigure.support.DefaultCacheFailureHandler;
import org.dw.cache.autoconfigure.support.LocalInvalidationSubscriber;
import org.dw.cache.autoconfigure.support.NoopCacheGuard;
import org.dw.cache.autoconfigure.support.SpringQuickCacheEventPublisher;
import org.dw.cache.core.AsyncCacheMutationCoordinator;
import org.dw.cache.core.AsyncCacheReadCoordinator;
import org.dw.cache.core.AsyncSingleFlight;
import org.dw.cache.core.CacheChangeSignalHub;
import org.dw.cache.core.CacheFailureTranslator;
import org.dw.cache.core.CacheLeaseCoordinator;
import org.dw.cache.core.CacheLoadExecutor;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.CacheReadCoordinator;
import org.dw.cache.core.CacheRefreshCoordinator;
import org.dw.cache.core.CacheRemoteCapabilityDescriptor;
import org.dw.cache.core.CacheWriteCoordinator;
import org.dw.cache.core.DefaultQuickAsyncCacheGateway;
import org.dw.cache.core.DefaultQuickCacheGateway;
import org.dw.cache.core.SyncSingleFlight;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.support.InMemoryRefreshWindow;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

/**
 * QuickCache 核心自动装配（仅依赖 api 与 core，零可选技术栈字节码引用）。
 */
@AutoConfiguration
@ConditionalOnQuickCacheEnabled
@EnableConfigurationProperties(QuickCacheProperties.class)
public class QuickCacheCoreAutoConfiguration {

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
    public CachePolicyResolver cachePolicyResolver(
            @Qualifier("quickCachePolicyDefinitions") Map<String, CachePolicyDefinition> definitions) {
        return new CachePolicyResolver(definitions);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheFailureTranslator cacheFailureTranslator() {
        return new CacheFailureTranslator();
    }

    @Bean
    @ConditionalOnMissingBean(CacheGuard.class)
    public CacheGuard cacheGuard() {
        return new NoopCacheGuard();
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

    @Bean(name = "quickCacheScheduler", destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = "quickCacheScheduler")
    public ScheduledExecutorService quickCacheScheduler(QuickCacheProperties properties) {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(
                Math.max(1, properties.getRefreshExecutorThreads()), runnable -> {
                    Thread thread = new Thread(runnable, "quick-cache-scheduler");
                    thread.setDaemon(true);
                    return thread;
                });
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }

    @Bean(name = "quickCacheLoadExecutorService", destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = "quickCacheLoadExecutorService")
    public ExecutorService quickCacheLoadExecutorService(QuickCacheProperties properties) {
        int threads = Math.max(2, properties.getRefreshExecutorThreads());
        ThreadPoolExecutor executor = new ThreadPoolExecutor(threads, threads, 60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), runnable -> {
                    Thread thread = new Thread(runnable, "quick-cache-loader");
                    thread.setDaemon(true);
                    return thread;
                });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheLoadExecutor cacheLoadExecutor(
            @Qualifier("quickCacheLoadExecutorService") ExecutorService quickCacheLoadExecutorService) {
        return new CacheLoadExecutor(quickCacheLoadExecutorService);
    }

    @Bean
    @ConditionalOnMissingBean(CacheRefreshWindow.class)
    public CacheRefreshWindow fallbackCacheRefreshWindow(QuickCacheProperties properties) {
        return new InMemoryRefreshWindow(maximumInflight(properties));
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
    public CacheLeaseCoordinator leaseCoordinator(
            @Qualifier("quickCacheScheduler") ScheduledExecutorService scheduler) {
        return new CacheLeaseCoordinator(scheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheRefreshCoordinator cacheRefreshCoordinator(CacheRefreshWindow window,
            @Qualifier("quickCacheScheduler") ScheduledExecutorService scheduler) {
        return new CacheRefreshCoordinator(window, scheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheChangeSignalHub cacheChangeSignalHub(ObjectProvider<CacheInvalidationBus> bus,
            @Qualifier("quickCacheScheduler") ScheduledExecutorService scheduler) {
        return new CacheChangeSignalHub(bus.getIfAvailable(NoopCacheInvalidationBus::new), scheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncSingleFlight asyncSingleFlight(QuickCacheProperties properties) {
        return new AsyncSingleFlight(maximumInflight(properties), maximumTimeout(properties));
    }

    @Bean
    @ConditionalOnMissingBean(QuickCacheGateway.class)
    public QuickCacheGateway quickCacheGateway(CacheReadCoordinator read, CacheWriteCoordinator write,
            CachePolicyResolver policies, SyncSingleFlight flights, ObjectProvider<CacheLeaseService> leases,
            CacheLeaseCoordinator leaseCoordinator, CacheRefreshCoordinator refreshCoordinator,
            CacheChangeSignalHub changeSignals, CacheLoadExecutor loadExecutor) {
        return new DefaultQuickCacheGateway(read, write, policies, flights, leases.getIfAvailable(), leaseCoordinator,
                refreshCoordinator, changeSignals, loadExecutor);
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
            CacheFailureHandler failures, QuickCacheEventPublisher events, CacheFailureTranslator translator,
            QuickCacheProperties properties) {
        return new AsyncCacheMutationCoordinator(local.getIfAvailable(), remote.getIfAvailable(), bus.getIfAvailable(),
                failures, events, translator, properties.getInstanceId());
    }

    @Bean
    @ConditionalOnMissingBean(QuickAsyncCacheGateway.class)
    public QuickAsyncCacheGateway asyncGateway(AsyncCacheReadCoordinator read, AsyncCacheMutationCoordinator mutation,
            CachePolicyResolver policies, AsyncSingleFlight flights, ObjectProvider<AsyncCacheLeaseService> leases,
            @Qualifier("quickCacheScheduler") ScheduledExecutorService scheduler,
            CacheRefreshCoordinator refreshCoordinator, CacheChangeSignalHub changeSignals) {
        return new DefaultQuickAsyncCacheGateway(read, mutation, policies, flights, leases.getIfAvailable(), scheduler,
                refreshCoordinator, changeSignals);
    }

    @Bean
    public CacheRemoteCapabilityDescriptor syncRemoteCapabilityDescriptor(QuickCacheGateway gateway) {
        if (gateway instanceof DefaultQuickCacheGateway defaultGateway) {
            return new CacheRemoteCapabilityDescriptor("sync", true, defaultGateway.hasRemoteStore(),
                    defaultGateway.hasInvalidationBus());
        }
        return new CacheRemoteCapabilityDescriptor("sync", false, true, true);
    }

    @Bean
    public CacheRemoteCapabilityDescriptor asyncRemoteCapabilityDescriptor(QuickAsyncCacheGateway gateway) {
        if (gateway instanceof DefaultQuickAsyncCacheGateway defaultGateway) {
            return new CacheRemoteCapabilityDescriptor("async", true, defaultGateway.hasRemoteStore(),
                    defaultGateway.hasInvalidationBus());
        }
        return new CacheRemoteCapabilityDescriptor("async", false, true, true);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheCoreConfigurationValidator quickCacheCoreConfigurationValidator(QuickCacheProperties properties,
            List<CacheRemoteCapabilityDescriptor> capabilities) {
        return new QuickCacheCoreConfigurationValidator(properties, capabilities);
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
