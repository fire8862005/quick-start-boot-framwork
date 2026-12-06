package org.dw.cache.autoconfigure;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

import org.dw.cache.autoconfigure.support.QuickCacheMetricsListener;
import org.dw.cache.core.AsyncSingleFlight;
import org.dw.cache.core.CacheLeaseCoordinator;
import org.dw.cache.core.CacheRefreshCoordinator;
import org.dw.cache.core.SyncSingleFlight;
import org.dw.cache.reactive.ReactiveRefreshCoordinator;
import org.dw.cache.reactive.ReactiveSingleFlight;
import org.dw.cache.store.caffeine.CaffeineCacheStore;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

/**
 * Micrometer 指标自动装配，按 Core / Caffeine / Reactive 能力严格拆分嵌套配置以保证字节码隔离。
 */
@AutoConfiguration(
        after = { QuickCacheCoreAutoConfiguration.class, QuickCacheCaffeineAutoConfiguration.class,
                QuickCacheReactiveAutoConfiguration.class },
        afterName = "org.springframework.boot.actuate.autoconfigure.metrics.CompositeMeterRegistryAutoConfiguration")
@ConditionalOnQuickCacheEnabled
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnBean(MeterRegistry.class)
public class QuickCacheMetricsAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    static class CoreMetricsConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public QuickCacheMetricsListener quickCacheMetricsListener(MeterRegistry registry) {
            return new QuickCacheMetricsListener(registry);
        }

        @Bean
        @ConditionalOnBean({ SyncSingleFlight.class, AsyncSingleFlight.class, CacheLeaseCoordinator.class,
                CacheRefreshCoordinator.class })
        @ConditionalOnMissingBean(name = "quickCacheCoreRuntimeMetricsBinder")
        public Object quickCacheCoreRuntimeMetricsBinder(MeterRegistry registry, SyncSingleFlight sync,
                AsyncSingleFlight async, CacheLeaseCoordinator leases, CacheRefreshCoordinator refresh) {
            bindSingleFlight(registry, "sync", sync, sync::inflightCount, sync::reusedCount, sync::timeoutCount,
                    sync::rejectedCount);
            bindSingleFlight(registry, "async", async, async::inflightCount, async::reusedCount, async::timeoutCount,
                    async::rejectedCount);
            FunctionCounter
                .builder("quick.cache.lease.renewal.failures", leases, ignored -> leases.renewalFailureCount())
                .register(registry);
            bindRefresh(registry, "sync-async", refresh, refresh::submittedCount, refresh::succeededCount,
                    refresh::failedCount, refresh::suppressedCount);
            return new Object();
        }

    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(CaffeineCacheStore.class)
    static class CaffeineMetricsConfiguration {

        @Bean
        @ConditionalOnBean(CaffeineCacheStore.class)
        @ConditionalOnMissingBean(name = "quickCacheCaffeineRuntimeMetricsBinder")
        public Object quickCacheCaffeineRuntimeMetricsBinder(MeterRegistry registry, CaffeineCacheStore localStore) {
            Gauge.builder("quick.cache.local.size", localStore, CaffeineCacheStore::estimatedSize).register(registry);
            FunctionCounter.builder("quick.cache.local.evictions", localStore, store -> store.stats().evictionCount())
                .register(registry);
            FunctionCounter.builder("quick.cache.local.hits", localStore, store -> store.stats().hitCount())
                .register(registry);
            FunctionCounter.builder("quick.cache.local.misses", localStore, store -> store.stats().missCount())
                .register(registry);
            return new Object();
        }

    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({ Mono.class, ReactiveSingleFlight.class, ReactiveRefreshCoordinator.class })
    static class ReactiveMetricsConfiguration {

        @Bean
        @ConditionalOnBean({ ReactiveSingleFlight.class, ReactiveRefreshCoordinator.class })
        @ConditionalOnMissingBean(name = "quickCacheReactiveRuntimeMetricsBinder")
        public Object quickCacheReactiveRuntimeMetricsBinder(MeterRegistry registry, ReactiveSingleFlight reactive,
                ReactiveRefreshCoordinator reactiveRefresh) {
            bindSingleFlight(registry, "reactive", reactive, reactive::inflightCount, reactive::reusedCount,
                    reactive::timeoutCount, reactive::rejectedCount);
            bindRefresh(registry, "reactive", reactiveRefresh, reactiveRefresh::submittedCount,
                    reactiveRefresh::succeededCount, reactiveRefresh::failedCount, reactiveRefresh::suppressedCount);
            return new Object();
        }

    }

    private static void bindSingleFlight(MeterRegistry registry, String model, Object owner,
            java.util.function.IntSupplier inflight, java.util.function.LongSupplier reused,
            java.util.function.LongSupplier timedOut, java.util.function.LongSupplier rejected) {
        Gauge.builder("quick.cache.single.flight.inflight", owner, ignored -> inflight.getAsInt())
            .tag("model", model)
            .register(registry);
        FunctionCounter.builder("quick.cache.single.flight.reused", owner, ignored -> reused.getAsLong())
            .tag("model", model)
            .register(registry);
        FunctionCounter.builder("quick.cache.single.flight.timeouts", owner, ignored -> timedOut.getAsLong())
            .tag("model", model)
            .register(registry);
        FunctionCounter.builder("quick.cache.single.flight.rejected", owner, ignored -> rejected.getAsLong())
            .tag("model", model)
            .register(registry);
    }

    private static void bindRefresh(MeterRegistry registry, String model, Object owner,
            java.util.function.LongSupplier submitted, java.util.function.LongSupplier succeeded,
            java.util.function.LongSupplier failed, java.util.function.LongSupplier suppressed) {
        FunctionCounter.builder("quick.cache.refresh.submitted", owner, ignored -> submitted.getAsLong())
            .tag("model", model)
            .register(registry);
        FunctionCounter.builder("quick.cache.refresh.succeeded", owner, ignored -> succeeded.getAsLong())
            .tag("model", model)
            .register(registry);
        FunctionCounter.builder("quick.cache.refresh.failed", owner, ignored -> failed.getAsLong())
            .tag("model", model)
            .register(registry);
        FunctionCounter.builder("quick.cache.refresh.suppressed", owner, ignored -> suppressed.getAsLong())
            .tag("model", model)
            .register(registry);
    }

}
