package org.dw.cache.autoconfigure.support;

import org.dw.cache.core.AsyncSingleFlight;
import org.dw.cache.core.CacheLeaseCoordinator;
import org.dw.cache.core.CacheRefreshCoordinator;
import org.dw.cache.core.SyncSingleFlight;
import org.dw.cache.reactive.ReactiveRefreshCoordinator;
import org.dw.cache.reactive.ReactiveSingleFlight;
import org.dw.cache.store.caffeine.CaffeineCacheStore;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * QuickCache 运行时组件指标绑定器。
 *
 * <p>
 * 所有标签只包含执行模型或阶段等有限集合，不使用完整业务键。
 * </p>
 */
public final class QuickCacheRuntimeMetrics {

    public QuickCacheRuntimeMetrics(MeterRegistry registry, SyncSingleFlight sync, AsyncSingleFlight async,
            ReactiveSingleFlight reactive, CacheLeaseCoordinator leases, CacheRefreshCoordinator refresh,
            ReactiveRefreshCoordinator reactiveRefresh, CaffeineCacheStore localStore) {
        bindSingleFlight(registry, "sync", sync, sync::inflightCount, sync::reusedCount, sync::timeoutCount,
                sync::rejectedCount);
        bindSingleFlight(registry, "async", async, async::inflightCount, async::reusedCount, async::timeoutCount,
                async::rejectedCount);
        bindSingleFlight(registry, "reactive", reactive, reactive::inflightCount, reactive::reusedCount,
                reactive::timeoutCount, reactive::rejectedCount);

        FunctionCounter.builder("quick.cache.lease.renewal.failures", leases, ignored -> leases.renewalFailureCount())
            .register(registry);
        bindRefresh(registry, "sync-async", refresh, refresh::submittedCount, refresh::succeededCount,
                refresh::failedCount, refresh::suppressedCount);
        bindRefresh(registry, "reactive", reactiveRefresh, reactiveRefresh::submittedCount,
                reactiveRefresh::succeededCount, reactiveRefresh::failedCount, reactiveRefresh::suppressedCount);

        Gauge.builder("quick.cache.local.size", localStore, CaffeineCacheStore::estimatedSize).register(registry);
        FunctionCounter.builder("quick.cache.local.evictions", localStore, store -> store.stats().evictionCount())
            .register(registry);
        FunctionCounter.builder("quick.cache.local.hits", localStore, store -> store.stats().hitCount())
            .register(registry);
        FunctionCounter.builder("quick.cache.local.misses", localStore, store -> store.stats().missCount())
            .register(registry);
    }

    private void bindSingleFlight(MeterRegistry registry, String model, Object owner,
            java.util.function.IntSupplier inflight, java.util.function.LongSupplier reused,
            java.util.function.LongSupplier timedOut, java.util.function.LongSupplier rejected) {
        Gauge.builder("quick.cache.single.flight.inflight", owner, ignored -> inflight.getAsInt())
            .tag("model", model)
            .register(registry);
        counter(registry, "quick.cache.single.flight.reused", model, owner, reused);
        counter(registry, "quick.cache.single.flight.timeouts", model, owner, timedOut);
        counter(registry, "quick.cache.single.flight.rejected", model, owner, rejected);
    }

    private void bindRefresh(MeterRegistry registry, String model, Object owner,
            java.util.function.LongSupplier submitted, java.util.function.LongSupplier succeeded,
            java.util.function.LongSupplier failed, java.util.function.LongSupplier suppressed) {
        counter(registry, "quick.cache.refresh.submitted", model, owner, submitted);
        counter(registry, "quick.cache.refresh.succeeded", model, owner, succeeded);
        counter(registry, "quick.cache.refresh.failed", model, owner, failed);
        counter(registry, "quick.cache.refresh.suppressed", model, owner, suppressed);
    }

    private void counter(MeterRegistry registry, String name, String model, Object owner,
            java.util.function.LongSupplier value) {
        FunctionCounter.builder(name, owner, ignored -> value.getAsLong()).tag("model", model).register(registry);
    }

}
