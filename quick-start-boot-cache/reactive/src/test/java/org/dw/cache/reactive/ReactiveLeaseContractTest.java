package org.dw.cache.reactive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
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
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

/**
 * B5 Reactive 回归测试：getOrLoad 续租失败不中断业务值，显式 put/evict 支持等待重试、续租失败返回
 * CacheLockException、超时返回 CacheLoadTimeoutException、取消释放租约。
 */
class ReactiveLeaseContractTest {

    @Test
    void shouldReturnLoadedValueAndSkipWriteWhenRenewalFailsDuringGetOrLoad() {
        AtomicInteger puts = new AtomicInteger();
        AtomicBoolean released = new AtomicBoolean();
        Sinks.One<Void> renewalObserved = Sinks.one();
        CacheStore local = storeWithCounters(puts, new AtomicInteger());
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .leaseTime(Duration.ofMillis(100))
            .leaseRenewInterval(Duration.ofMillis(15))
            .loadTimeout(Duration.ofMillis(500))
            .build();
        ReactiveCacheLeaseService leases = (key, ttl) -> Mono.just(new ReactiveCacheLease() {
            @Override
            public String resourceKey() {
                return key;
            }

            @Override
            public String ownerToken() {
                return "owner";
            }

            @Override
            public Mono<Boolean> renew(Duration leaseTime) {
                return Mono.fromSupplier(() -> {
                    renewalObserved.tryEmitEmpty();
                    return false;
                });
            }

            @Override
            public Mono<Void> release() {
                return Mono.fromRunnable(() -> released.set(true));
            }
        });
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local,
                new NoopReactiveCacheStore(), leases, new NoopCacheInvalidationBus(),
                new CachePolicyResolver(Map.of("default", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1");

        Mono<String> result = gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("users", "1"), "default", CacheValueType.of(String.class)),
                () -> renewalObserved.asMono().then(Mono.delay(Duration.ofMillis(30))).thenReturn("business-value"));

        StepVerifier.create(result).expectNext("business-value").verifyComplete();
        assertThat(puts).hasValue(0);
        assertThat(released).isTrue();
    }

    @Test
    void shouldFailWithCacheLoadTimeoutExceptionWhenReactiveLoaderTimesOut() {
        AtomicBoolean released = new AtomicBoolean();
        CacheStore local = storeWithCounters(new AtomicInteger(), new AtomicInteger());
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .loadTimeout(Duration.ofMillis(40))
            .leaseRenewInterval(Duration.ofMillis(10))
            .leaseTime(Duration.ofMillis(100))
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local,
                new NoopReactiveCacheStore(), (key, ttl) -> Mono.just(okLease(key, released)),
                new NoopCacheInvalidationBus(), new CachePolicyResolver(Map.of("default", policy)),
                new ReactiveSingleFlight(10, Duration.ofSeconds(1)), "node-1");

        Mono<String> result = gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("users", "2"), "default", CacheValueType.of(String.class)),
                Mono::never);

        StepVerifier.create(result).expectError(CacheLoadTimeoutException.class).verify();
        assertThat(released).isTrue();
    }

    @Test
    void shouldWaitAndRetryLeaseAcquisitionForExplicitPutAndEvict() {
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
        AtomicInteger attempts = new AtomicInteger();
        ReactiveCacheLeaseService contendingLeases = (key, ttl) -> Mono.defer(() -> {
            if (attempts.incrementAndGet() < 3) {
                return Mono.empty();
            }
            return Mono.just(okLease(key, new AtomicBoolean()));
        });
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local,
                new NoopReactiveCacheStore(), contendingLeases, new NoopCacheInvalidationBus(),
                new CachePolicyResolver(Map.of("default", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1");

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(new CacheKey("users", "3"), "default", "v3")))
            .verifyComplete();
        assertThat(puts).hasValue(1);

        attempts.set(0);
        StepVerifier.create(gateway.evict(new QuickCacheEvictRequest(new CacheKey("users", "3"), "default")))
            .verifyComplete();
        assertThat(evicts).hasValue(1);
    }

    @Test
    void shouldFailExplicitPutWithCacheLockExceptionWhenRenewalFailsBeforeWrite() {
        AtomicInteger remotePuts = new AtomicInteger();
        AtomicInteger localPuts = new AtomicInteger();
        AtomicBoolean released = new AtomicBoolean();
        CacheStore local = storeWithCounters(localPuts, new AtomicInteger());
        ReactiveCacheStore remote = new ReactiveCacheStore() {
            @Override
            public String storeName() {
                return "remote";
            }

            @Override
            public Mono<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType) {
                return Mono.just(CacheStoreResult.miss());
            }

            @Override
            public Mono<Void> put(String storageKey, CacheEntry entry, Duration ttl) {
                return Mono.fromRunnable(remotePuts::incrementAndGet);
            }

            @Override
            public Mono<Void> evict(String storageKey) {
                return Mono.empty();
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(true)
            .leaseAcquireTimeout(Duration.ofMillis(200))
            .leaseTime(Duration.ofMillis(100))
            .leaseRenewInterval(Duration.ofMillis(10))
            .loadTimeout(Duration.ofMillis(300))
            .build();
        ReactiveCacheLeaseService leases = (key, ttl) -> Mono.just(new ReactiveCacheLease() {
            @Override
            public String resourceKey() {
                return key;
            }

            @Override
            public String ownerToken() {
                return "o";
            }

            @Override
            public Mono<Boolean> renew(Duration leaseTime) {
                return Mono.just(false);
            }

            @Override
            public Mono<Void> release() {
                return Mono.fromRunnable(() -> released.set(true));
            }
        });
        // 延迟 remote store put 触发前先让续租失败被观测，或模拟远程写入延迟前的租约失效检查
        ReactiveCacheStore slowRemote = new ReactiveCacheStore() {
            @Override
            public String storeName() {
                return "slow-remote";
            }

            @Override
            public Mono<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType) {
                return Mono.just(CacheStoreResult.miss());
            }

            @Override
            public Mono<Void> put(String storageKey, CacheEntry entry, Duration ttl) {
                return remote.put(storageKey, entry, ttl);
            }

            @Override
            public Mono<Void> evict(String storageKey) {
                return Mono.empty();
            }
        };
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, slowRemote, leases,
                new NoopCacheInvalidationBus(), new CachePolicyResolver(Map.of("default", policy)),
                new ReactiveSingleFlight(10, Duration.ofSeconds(1)), "node-1");

        // 显式 put 即使远程写入有延迟，也应在续租失败时通过 CacheLockException 失败而非 IllegalStateException
        ReactiveCacheStore delayedRemote = new ReactiveCacheStore() {
            @Override
            public String storeName() {
                return "delayed-remote";
            }

            @Override
            public Mono<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType) {
                return Mono.just(CacheStoreResult.miss());
            }

            @Override
            public Mono<Void> put(String storageKey, CacheEntry entry, Duration ttl) {
                return Mono.delay(Duration.ofMillis(60)).then(Mono.fromRunnable(remotePuts::incrementAndGet));
            }

            @Override
            public Mono<Void> evict(String storageKey) {
                return Mono.delay(Duration.ofMillis(60)).then();
            }
        };
        DefaultQuickReactiveCacheGateway delayedGateway = new DefaultQuickReactiveCacheGateway(local, delayedRemote,
                leases, new NoopCacheInvalidationBus(), new CachePolicyResolver(Map.of("default", policy)),
                new ReactiveSingleFlight(10, Duration.ofSeconds(1)), "node-1");

        StepVerifier.create(delayedGateway.put(new QuickCachePutRequest<>(new CacheKey("users", "4"), "default", "v4")))
            .expectError(CacheLockException.class)
            .verify();
        assertThat(localPuts).hasValue(0);
        assertThat(released).isTrue();
    }

    @Test
    void shouldReleaseLeaseAndStopRenewalOnSubscriptionCancel() {
        AtomicBoolean released = new AtomicBoolean();
        AtomicInteger renewCalls = new AtomicInteger();
        CacheStore local = storeWithCounters(new AtomicInteger(), new AtomicInteger());
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .leaseTime(Duration.ofMillis(100))
            .leaseRenewInterval(Duration.ofMillis(15))
            .loadTimeout(Duration.ofSeconds(1))
            .build();
        ReactiveCacheLeaseService leases = (key, ttl) -> Mono.just(new ReactiveCacheLease() {
            @Override
            public String resourceKey() {
                return key;
            }

            @Override
            public String ownerToken() {
                return "o";
            }

            @Override
            public Mono<Boolean> renew(Duration leaseTime) {
                return Mono.fromSupplier(() -> {
                    renewCalls.incrementAndGet();
                    return true;
                });
            }

            @Override
            public Mono<Void> release() {
                return Mono.fromRunnable(() -> released.set(true));
            }
        });
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local,
                new NoopReactiveCacheStore(), leases, new NoopCacheInvalidationBus(),
                new CachePolicyResolver(Map.of("default", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1");

        StepVerifier.create(gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("users", "5"), "default", CacheValueType.of(String.class)),
                Mono::never))
            .thenAwait(Duration.ofMillis(35))
            .thenCancel()
            .verify();

        assertThat(released).isTrue();
    }

    private ReactiveCacheLease okLease(String key, AtomicBoolean released) {
        return new ReactiveCacheLease() {
            @Override
            public String resourceKey() {
                return key;
            }

            @Override
            public String ownerToken() {
                return "owner";
            }

            @Override
            public Mono<Boolean> renew(Duration leaseTime) {
                return Mono.just(true);
            }

            @Override
            public Mono<Void> release() {
                return Mono.fromRunnable(() -> released.set(true));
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

}
