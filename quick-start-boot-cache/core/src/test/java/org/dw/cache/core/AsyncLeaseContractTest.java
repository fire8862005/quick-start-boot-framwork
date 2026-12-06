package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.exception.CacheLoadTimeoutException;
import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.AsyncCacheLease;
import org.dw.cache.api.port.AsyncCacheLeaseService;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

/**
 * B5 Async 回归测试：loadTimeout 抛出 CacheLoadTimeoutException，显式 put/evict 支持等待重试、超时抛
 * CacheLockException、写前续租失效明确失败。
 */
class AsyncLeaseContractTest {

    @Test
    void shouldFailWithCacheLoadTimeoutExceptionWhenAsyncLoaderTimesOut() {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            CacheStore local = storeWithCounters(new AtomicInteger(), new AtomicInteger());
            CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .localEnabled(true)
                .remoteEnabled(false)
                .loadTimeout(Duration.ofMillis(40))
                .leaseRenewInterval(Duration.ofMillis(10))
                .leaseTime(Duration.ofMillis(100))
                .build();
            DefaultQuickAsyncCacheGateway gateway = new DefaultQuickAsyncCacheGateway(
                    new AsyncCacheReadCoordinator(local, null),
                    new AsyncCacheMutationCoordinator(local, null, null, "n"),
                    new CachePolicyResolver(Map.of("default", policy)),
                    new AsyncSingleFlight(10, Duration.ofSeconds(1)),
                    (key, ttl) -> CompletableFuture.completedFuture(Optional.of(okLease(key, new AtomicBoolean()))),
                    scheduler);

            CompletionStage<String> stage = gateway.getOrLoad(
                    new QuickCacheLoadRequest<>(new CacheKey("users", "1"), "default", CacheValueType.of(String.class)),
                    CompletableFuture::new);

            assertThatThrownBy(() -> stage.toCompletableFuture().get(1, TimeUnit.SECONDS))
                .hasCauseInstanceOf(CacheLoadTimeoutException.class);
        }
        finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void shouldWaitAndRetryLeaseAcquisitionForExplicitPutAndEvict() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            AtomicInteger puts = new AtomicInteger();
            AtomicInteger evicts = new AtomicInteger();
            CacheStore local = storeWithCounters(puts, evicts);
            CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .localEnabled(true)
                .remoteEnabled(false)
                .leaseAcquireTimeout(Duration.ofMillis(400))
                .leaseTime(Duration.ofMillis(100))
                .leaseRenewInterval(Duration.ofMillis(20))
                .loadTimeout(Duration.ofMillis(200))
                .build();
            AtomicInteger putAttempts = new AtomicInteger();
            AsyncCacheLeaseService contendingLease = (key, ttl) -> {
                if (putAttempts.incrementAndGet() < 3) {
                    return CompletableFuture.completedFuture(Optional.empty());
                }
                return CompletableFuture.completedFuture(Optional.of(okLease(key, new AtomicBoolean())));
            };
            DefaultQuickAsyncCacheGateway gateway = new DefaultQuickAsyncCacheGateway(
                    new AsyncCacheReadCoordinator(local, null),
                    new AsyncCacheMutationCoordinator(local, null, null, "n"),
                    new CachePolicyResolver(Map.of("default", policy)),
                    new AsyncSingleFlight(10, Duration.ofSeconds(1)), contendingLease, scheduler);

            gateway.put(new QuickCachePutRequest<>(new CacheKey("users", "2"), "default", "v2"))
                .toCompletableFuture()
                .get(1, TimeUnit.SECONDS);
            assertThat(puts).hasValue(1);

            putAttempts.set(0);
            gateway.evict(new QuickCacheEvictRequest(new CacheKey("users", "2"), "default"))
                .toCompletableFuture()
                .get(1, TimeUnit.SECONDS);
            assertThat(evicts).hasValue(1);
        }
        finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void shouldFailExplicitPutAndEvictWhenLeaseRenewalAlreadyFailed() {
        AtomicInteger puts = new AtomicInteger();
        AtomicInteger evicts = new AtomicInteger();
        AtomicBoolean released = new AtomicBoolean();
        AtomicBoolean cancelled = new AtomicBoolean();
        CacheStore local = storeWithCounters(puts, evicts);
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .leaseAcquireTimeout(Duration.ofMillis(200))
            .leaseTime(Duration.ofMillis(100))
            .leaseRenewInterval(Duration.ofMillis(10))
            .loadTimeout(Duration.ofMillis(200))
            .build();
        AsyncCacheLease failingRenewLease = new AsyncCacheLease() {
            @Override
            public String resourceKey() {
                return "k";
            }

            @Override
            public String ownerToken() {
                return "o";
            }

            @Override
            public CompletionStage<Boolean> renew(Duration leaseTime) {
                return CompletableFuture.completedFuture(false);
            }

            @Override
            public CompletionStage<Void> release() {
                released.set(true);
                return CompletableFuture.completedFuture(null);
            }
        };
        DefaultQuickAsyncCacheGateway gateway = new DefaultQuickAsyncCacheGateway(
                new AsyncCacheReadCoordinator(local, null), new AsyncCacheMutationCoordinator(local, null, null, "n"),
                new CachePolicyResolver(Map.of("default", policy)), new AsyncSingleFlight(10, Duration.ofSeconds(1)),
                (key, ttl) -> CompletableFuture.completedFuture(Optional.of(failingRenewLease)),
                immediateRunScheduler(cancelled));

        assertThatThrownBy(() -> gateway.put(new QuickCachePutRequest<>(new CacheKey("users", "3"), "default", "v3"))
            .toCompletableFuture()
            .get(1, TimeUnit.SECONDS)).hasCauseInstanceOf(CacheLockException.class);
        assertThat(puts).hasValue(0);
        assertThat(released).isTrue();
        assertThat(cancelled).isTrue();

        released.set(false);
        cancelled.set(false);
        assertThatThrownBy(() -> gateway.evict(new QuickCacheEvictRequest(new CacheKey("users", "3"), "default"))
            .toCompletableFuture()
            .get(1, TimeUnit.SECONDS)).hasCauseInstanceOf(CacheLockException.class);
        assertThat(evicts).hasValue(0);
        assertThat(released).isTrue();
        assertThat(cancelled).isTrue();
    }

    @Test
    void shouldCancelUnderlyingLoaderFutureBeforeReleasingLeaseOnTimeout() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            CacheStore local = storeWithCounters(new AtomicInteger(), new AtomicInteger());
            CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .localEnabled(true)
                .remoteEnabled(false)
                .loadTimeout(Duration.ofMillis(40))
                .leaseRenewInterval(Duration.ofMillis(10))
                .leaseTime(Duration.ofMillis(100))
                .build();
            java.util.List<String> timeline = new java.util.concurrent.CopyOnWriteArrayList<>();
            CompletableFuture<String> underlying = new CompletableFuture<>();
            underlying.whenComplete((v, err) -> {
                if (underlying.isCancelled()) {
                    timeline.add("loader-cancelled");
                }
            });
            AsyncCacheLease lease = new AsyncCacheLease() {
                @Override
                public String resourceKey() {
                    return "k";
                }

                @Override
                public String ownerToken() {
                    return "o";
                }

                @Override
                public CompletionStage<Boolean> renew(Duration leaseTime) {
                    return CompletableFuture.completedFuture(true);
                }

                @Override
                public CompletionStage<Void> release() {
                    timeline.add("lease-released");
                    return CompletableFuture.completedFuture(null);
                }
            };
            DefaultQuickAsyncCacheGateway gateway = new DefaultQuickAsyncCacheGateway(
                    new AsyncCacheReadCoordinator(local, null),
                    new AsyncCacheMutationCoordinator(local, null, null, "n"),
                    new CachePolicyResolver(Map.of("default", policy)),
                    new AsyncSingleFlight(10, Duration.ofSeconds(1)),
                    (key, ttl) -> CompletableFuture.completedFuture(Optional.of(lease)), scheduler);

            CompletionStage<String> stage = gateway.getOrLoad(new QuickCacheLoadRequest<>(new CacheKey("users", "to-1"),
                    "default", CacheValueType.of(String.class)), () -> underlying);

            assertThatThrownBy(() -> stage.toCompletableFuture().get(1, TimeUnit.SECONDS))
                .hasCauseInstanceOf(CacheLoadTimeoutException.class);
            assertThat(underlying.isCancelled()).isTrue();
            assertThat(timeline).containsExactly("loader-cancelled", "lease-released");
        }
        finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void shouldPropagateCallerCancellationToLoaderAndLeaseOnlyWhenLastCallerCancels() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            CacheStore local = storeWithCounters(new AtomicInteger(), new AtomicInteger());
            CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .localEnabled(true)
                .remoteEnabled(false)
                .loadTimeout(Duration.ofSeconds(2))
                .leaseRenewInterval(Duration.ofMillis(200))
                .leaseTime(Duration.ofSeconds(2))
                .build();
            AtomicBoolean released = new AtomicBoolean();
            CompletableFuture<String> underlying = new CompletableFuture<>();
            AsyncSingleFlight singleFlight = new AsyncSingleFlight(10, Duration.ofSeconds(2));
            DefaultQuickAsyncCacheGateway gateway = new DefaultQuickAsyncCacheGateway(
                    new AsyncCacheReadCoordinator(local, null),
                    new AsyncCacheMutationCoordinator(local, null, null, "n"),
                    new CachePolicyResolver(Map.of("default", policy)), singleFlight,
                    (key, ttl) -> CompletableFuture.completedFuture(Optional.of(okLease(key, released))), scheduler);

            QuickCacheLoadRequest<String> req = new QuickCacheLoadRequest<>(new CacheKey("users", "cancel-1"),
                    "default", CacheValueType.of(String.class));
            CompletableFuture<String> first = gateway.getOrLoad(req, () -> underlying).toCompletableFuture();
            CompletableFuture<String> second = gateway.getOrLoad(req, () -> underlying).toCompletableFuture();

            // 仅取消第一个调用方，不中断共享回源
            first.cancel(true);
            assertThat(underlying.isCancelled()).isFalse();
            assertThat(released).isFalse();

            // 最后一个调用方取消时，传播取消到底层 loader 并释放租约
            second.cancel(true);
            assertThat(underlying.isCancelled()).isTrue();
            assertThat(released).isTrue();
            assertThat(singleFlight.inflightCount()).isZero();
        }
        finally {
            scheduler.shutdownNow();
        }
    }

    private AsyncCacheLease okLease(String key, AtomicBoolean released) {
        return new AsyncCacheLease() {
            @Override
            public String resourceKey() {
                return key;
            }

            @Override
            public String ownerToken() {
                return "owner";
            }

            @Override
            public CompletionStage<Boolean> renew(Duration leaseTime) {
                return CompletableFuture.completedFuture(true);
            }

            @Override
            public CompletionStage<Void> release() {
                released.set(true);
                return CompletableFuture.completedFuture(null);
            }
        };
    }

    private CacheStore storeWithCounters(AtomicInteger puts, AtomicInteger evicts) {
        return new CacheStore() {
            @Override
            public String storeName() {
                return "local";
            }

            @Override
            public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
                return CacheStoreResult.miss();
            }

            @Override
            public void put(String storageKey, CacheEntry entry, Duration ttl) {
                puts.incrementAndGet();
            }

            @Override
            public void evict(String storageKey) {
                evicts.incrementAndGet();
            }
        };
    }

    private ScheduledExecutorService immediateRunScheduler(AtomicBoolean cancelled) {
        return (ScheduledExecutorService) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ScheduledExecutorService.class }, (proxy, method, args) -> {
                    if ("scheduleAtFixedRate".equals(method.getName())) {
                        ((Runnable) args[0]).run();
                        return new ScheduledFuture<Object>() {
                            @Override
                            public long getDelay(TimeUnit unit) {
                                return 0;
                            }

                            @Override
                            public int compareTo(java.util.concurrent.Delayed other) {
                                return 0;
                            }

                            @Override
                            public boolean cancel(boolean mayInterruptIfRunning) {
                                cancelled.set(true);
                                return true;
                            }

                            @Override
                            public boolean isCancelled() {
                                return cancelled.get();
                            }

                            @Override
                            public boolean isDone() {
                                return cancelled.get();
                            }

                            @Override
                            public Object get() {
                                return null;
                            }

                            @Override
                            public Object get(long timeout, TimeUnit unit) {
                                return null;
                            }
                        };
                    }
                    return null;
                });
    }

}
