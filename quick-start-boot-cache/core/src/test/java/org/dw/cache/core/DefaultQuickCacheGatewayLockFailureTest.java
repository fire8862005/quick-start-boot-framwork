package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

class DefaultQuickCacheGatewayLockFailureTest {

    @Test
    void shouldNotFallbackToSourceWhenLockCannotBeAcquired() {
        AtomicInteger loadCount = new AtomicInteger();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("locked")
                .remoteEnabled(true)
                .distributedLockEnabled(true)
                .lockLeaseTime(Duration.ofMillis(100))
                .build();
        CachePolicyResolver resolver = new CachePolicyResolver(Map.of("locked", policy));
        CacheReadCoordinator readCoordinator = new CacheReadCoordinator(null, new EmptyStore(), new RejectingLockService(),
                failure -> {
                }, event -> {
                }, new CacheFailureTranslator());
        CacheWriteCoordinator writeCoordinator = new CacheWriteCoordinator(null, null, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator(), "instance");
        DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(resolver, readCoordinator, writeCoordinator,
                new CacheRefreshCoordinator(failure -> {
                }, event -> {
                }, new CacheFailureTranslator(), new java.util.concurrent.ScheduledThreadPoolExecutor(1), null),
                new SingleFlightService(),
                null);

        assertThatThrownBy(() -> gateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey("user", "1"), "locked", String.class),
                () -> {
                    loadCount.incrementAndGet();
                    return "value";
                }))
                .isInstanceOf(CacheLockException.class);

        assertThat(loadCount).hasValue(0);
    }

    private static final class EmptyStore implements CacheStore {
        @Override
        public String storeName() {
            return "remote";
        }

        @Override
        public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
            return Optional.empty();
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
        }

        @Override
        public void evict(String storageKey) {
        }
    }

    private static final class RejectingLockService implements CacheLockService {
        @Override
        public Optional<org.dw.cache.api.port.CacheLockToken> tryLock(String key, Duration waitTime, Duration leaseTime) {
            return Optional.empty();
        }
    }
}
