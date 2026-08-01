package org.dw.cache.reactive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.dw.cache.core.support.NoopCacheStore;
import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class DefaultQuickReactiveCacheGatewayTest {

    @Test
    void shouldRefreshLogicalExpiredValueWithManagedSubscription() {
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
        ReactiveRefreshCoordinator refresh = new ReactiveRefreshCoordinator((key, cooldown) -> true);
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local,
                new NoopReactiveCacheStore(), new NoopReactiveCacheLeaseService(), new NoopCacheInvalidationBus(),
                new CachePolicyResolver(Map.of("default", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "test", refresh);
        AtomicInteger loads = new AtomicInteger();

        StepVerifier.create(gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("users", "42"), "default", CacheValueType.of(String.class)),
                () -> Mono.just("foreground"), () -> Mono.fromSupplier(() -> {
                    loads.incrementAndGet();
                    return "new";
                }), value -> true))
            .expectNext("old")
            .verifyComplete();

        long deadline = System.nanoTime() + Duration.ofSeconds(1).toNanos();
        while (!"new".equals(stored.get().getValue()) && System.nanoTime() < deadline) {
            Thread.yield();
        }
        assertThat(stored.get().getValue()).isEqualTo("new");
        assertThat(loads).hasValue(1);
        refresh.close();
    }

    @Test
    void shouldTreatEmptyLoaderAsBusinessNullWithoutRetrying() {
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(false)
            .remoteEnabled(false)
            .leaseAcquireTimeout(Duration.ofMillis(200))
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(new NoopCacheStore("local"),
                new NoopReactiveCacheStore(), new NoopReactiveCacheLeaseService(), new NoopCacheInvalidationBus(),
                new CachePolicyResolver(Map.of("default", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "test");
        AtomicInteger loads = new AtomicInteger();

        Mono<String> result = gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("users", "42"), "default", CacheValueType.of(String.class)),
                () -> Mono.defer(() -> {
                    loads.incrementAndGet();
                    return Mono.empty();
                }));

        StepVerifier.create(result).verifyComplete();
        assertThat(loads).hasValue(1);
    }

}
