package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.port.CacheLease;
import org.dw.cache.api.port.CacheLeaseService;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

class DefaultQuickCacheGatewayTest {

    @Test
    void shouldReleaseLeaseAndClearSingleFlightWhenLoaderTimesOut() {
        CacheStore local = new CacheStore() {
            @Override
            public String storeName() {
                return "local";
            }

            @Override
            public CacheStoreResult get(String key, CacheValueType<?> type) {
                return CacheStoreResult.miss();
            }

            @Override
            public void put(String key, CacheEntry entry, Duration ttl) {
            }

            @Override
            public void evict(String key) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .loadTimeout(Duration.ofMillis(50))
            .leaseRenewInterval(Duration.ofMillis(10))
            .leaseTime(Duration.ofMillis(100))
            .build();
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        var loaders = Executors.newSingleThreadExecutor();
        AtomicBoolean released = new AtomicBoolean();
        CacheLease lease = new CacheLease() {
            @Override
            public String resourceKey() {
                return "lease";
            }

            @Override
            public String ownerToken() {
                return "owner";
            }

            @Override
            public boolean renew(Duration leaseTime) {
                return true;
            }

            @Override
            public void close() {
                released.set(true);
            }
        };
        SyncSingleFlight flights = new SyncSingleFlight(10, Duration.ofSeconds(1));
        CacheReadCoordinator read = new CacheReadCoordinator(local, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator());
        CacheWriteCoordinator write = new CacheWriteCoordinator(local, null, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator(), "test");
        DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(read, write,
                new CachePolicyResolver(Map.of("default", policy)), flights, (key, ttl) -> Optional.of(lease),
                new CacheLeaseCoordinator(scheduler), null, null, new CacheLoadExecutor(loaders));

        assertThatThrownBy(() -> gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("users", "42"), "default", CacheValueType.of(String.class)),
                () -> {
                    try {
                        Thread.sleep(10_000L);
                    }
                    catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    }
                    return "late";
                }))
            .isInstanceOf(org.dw.cache.api.exception.CacheLoadTimeoutException.class);
        assertThat(released).isTrue();
        assertThat(flights.inflightCount()).isZero();
        loaders.shutdownNow();
        scheduler.shutdownNow();
    }

    @Test
    void shouldReturnStaleValueAndRefreshThroughSingleFlightAndLease() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        CountDownLatch refreshed = new CountDownLatch(1);
        CacheEntry stale = CacheEntry.of("old").withLogicalExpiry(System.currentTimeMillis() - 1);
        java.util.concurrent.atomic.AtomicReference<CacheEntry> stored = new java.util.concurrent.atomic.AtomicReference<>(
                stale);
        CacheStore local = new CacheStore() {
            @Override
            public String storeName() {
                return "local";
            }

            @Override
            public CacheStoreResult get(String key, CacheValueType<?> type) {
                return CacheStoreResult.hit(stored.get(), Duration.ofMinutes(1));
            }

            @Override
            public void put(String key, CacheEntry entry, Duration ttl) {
                stored.set(entry);
                refreshed.countDown();
            }

            @Override
            public void evict(String key) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .logicalExpireAfter(Duration.ofSeconds(30))
            .refreshCooldown(Duration.ofSeconds(1))
            .build();
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        CacheReadCoordinator read = new CacheReadCoordinator(local, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator());
        CacheWriteCoordinator write = new CacheWriteCoordinator(local, null, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator(), "test");
        CacheRefreshCoordinator refresh = new CacheRefreshCoordinator((key, cooldown) -> true, scheduler);
        DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(read, write,
                new CachePolicyResolver(Map.of("default", policy)), new SyncSingleFlight(10, Duration.ofSeconds(2)),
                (key, ttl) -> Optional.of(new TestLease(key)), new CacheLeaseCoordinator(scheduler), refresh);

        String result = gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("user", "1"), "default", CacheValueType.of(String.class)),
                () -> "foreground", () -> {
                    loads.incrementAndGet();
                    return "new";
                }, value -> true);

        assertThat(result).isEqualTo("old");
        assertThat(refreshed.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(loads).hasValue(1);
        assertThat(stored.get().getValue()).isEqualTo("new");
        scheduler.shutdownNow();
    }

    @Test
    void shouldRecheckRemoteAfterAcquiringLease() {
        AtomicInteger reads = new AtomicInteger();
        AtomicInteger loads = new AtomicInteger();
        CacheStore remote = new CacheStore() {
            @Override
            public String storeName() {
                return "remote";
            }

            @Override
            public CacheStoreResult get(String key, CacheValueType<?> type) {
                return reads.incrementAndGet() >= 2
                        ? CacheStoreResult.hit(CacheEntry.of("remote"), Duration.ofSeconds(10))
                        : CacheStoreResult.miss();
            }

            @Override
            public void put(String key, CacheEntry entry, Duration ttl) {
            }

            @Override
            public void evict(String key) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(false)
            .remoteEnabled(true)
            .build();
        CacheReadCoordinator read = new CacheReadCoordinator(null, remote, failure -> {
        }, event -> {
        }, new CacheFailureTranslator());
        CacheWriteCoordinator write = new CacheWriteCoordinator(null, remote, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator(), "test");
        CacheLeaseService leases = (key, ttl) -> Optional.of(new TestLease(key));
        DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(read, write,
                new CachePolicyResolver(Map.of("default", policy)), new SyncSingleFlight(10, Duration.ofSeconds(2)),
                leases,
                new CacheLeaseCoordinator(java.util.concurrent.Executors.newSingleThreadScheduledExecutor(runnable -> {
                    Thread thread = new Thread(runnable);
                    thread.setDaemon(true);
                    return thread;
                })));

        String result = gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("user", "1"), "default", CacheValueType.of(String.class)),
                () -> {
                    loads.incrementAndGet();
                    return "loaded";
                });

        assertThat(result).isEqualTo("remote");
        assertThat(loads).hasValue(0);
    }

    private record TestLease(String resourceKey) implements CacheLease {
        @Override
        public String ownerToken() {
            return "owner";
        }

        @Override
        public boolean renew(Duration leaseTime) {
            return true;
        }

        @Override
        public void close() {
        }
    }

}
