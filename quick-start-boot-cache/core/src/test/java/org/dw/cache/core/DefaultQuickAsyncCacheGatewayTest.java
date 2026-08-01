package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.port.AsyncCacheLease;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

class DefaultQuickAsyncCacheGatewayTest {

    @Test
    void shouldRefreshLogicalExpiredValueWithoutDelayingCaller() throws Exception {
        AtomicReference<CacheEntry> stored = new AtomicReference<>(
                CacheEntry.of("old").withLogicalExpiry(System.currentTimeMillis() - 1));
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
            }

            @Override
            public void evict(String key) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .logicalExpireAfter(Duration.ofSeconds(30))
            .build();
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        AsyncCacheReadCoordinator read = new AsyncCacheReadCoordinator(local, null);
        AsyncCacheMutationCoordinator mutation = new AsyncCacheMutationCoordinator(local, null, null, "test");
        CacheRefreshCoordinator refresh = new CacheRefreshCoordinator((key, cooldown) -> true, scheduler);
        AtomicInteger loads = new AtomicInteger();
        DefaultQuickAsyncCacheGateway gateway = new DefaultQuickAsyncCacheGateway(read, mutation,
                new CachePolicyResolver(Map.of("default", policy)), new AsyncSingleFlight(10, Duration.ofSeconds(2)),
                (key, ttl) -> CompletableFuture.completedFuture(Optional.of(new TestAsyncLease(key))), scheduler,
                refresh);

        String result = gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("users", "42"), "default", CacheValueType.of(String.class)),
                () -> CompletableFuture.completedFuture("foreground"), () -> {
                    loads.incrementAndGet();
                    return CompletableFuture.completedFuture("new");
                }, value -> true)
            .toCompletableFuture()
            .get(1, TimeUnit.SECONDS);

        assertThat(result).isEqualTo("old");
        org.awaitility.Awaitility.await()
            .atMost(Duration.ofSeconds(1))
            .untilAsserted(() -> assertThat(stored.get().getValue()).isEqualTo("new"));
        assertThat(loads).hasValue(1);
        scheduler.shutdownNow();
    }

    private record TestAsyncLease(String resourceKey) implements AsyncCacheLease {
        @Override
        public String ownerToken() {
            return "owner";
        }

        @Override
        public java.util.concurrent.CompletionStage<Boolean> renew(Duration leaseTime) {
            return CompletableFuture.completedFuture(true);
        }

        @Override
        public java.util.concurrent.CompletionStage<Void> release() {
            return CompletableFuture.completedFuture(null);
        }
    }

}
