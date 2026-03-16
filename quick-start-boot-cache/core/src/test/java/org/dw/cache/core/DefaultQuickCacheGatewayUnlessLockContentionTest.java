package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

class DefaultQuickCacheGatewayUnlessLockContentionTest {

    @Test
    void shouldLoadSuccessfullyWhenLeaderDoesNotPopulateCache() {
        AtomicInteger loadCount = new AtomicInteger();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .remoteEnabled(true)
                .distributedLockEnabled(true)
                .lockLeaseTime(Duration.ofMillis(200))
                .build();
        CachePolicyResolver resolver = new CachePolicyResolver(Map.of("default", policy));
        ToggleLockService lockService = new ToggleLockService();
        CacheStore remoteStore = new CacheStore() {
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
        };
        CacheReadCoordinator readCoordinator = new CacheReadCoordinator(null, remoteStore, lockService,
                failure -> {
                }, event -> {
                }, new CacheFailureTranslator());
        CacheWriteCoordinator writeCoordinator = new CacheWriteCoordinator(null, remoteStore, null,
                failure -> {
                }, event -> {
                }, new CacheFailureTranslator(), "instance");
        DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(resolver, readCoordinator, writeCoordinator,
                new CacheRefreshCoordinator(failure -> {
                }, event -> {
                }, new CacheFailureTranslator(), new java.util.concurrent.ScheduledThreadPoolExecutor(1), null),
                new SingleFlightService(),
                null);

        String value = gateway.getOrLoad(new QuickCacheLoadRequest<>(new CacheKey("user", "1"), "default", String.class),
                () -> {
                    loadCount.incrementAndGet();
                    return "value";
                },
                ignored -> false);

        assertThat(value).isEqualTo("value");
        assertThat(loadCount).hasValue(1);
    }

    private static final class ToggleLockService implements CacheLockService {
        private boolean granted;

        @Override
        public Optional<org.dw.cache.api.port.CacheLockToken> tryLock(String key, Duration waitTime, Duration leaseTime) {
            if (!granted) {
                granted = true;
                return Optional.empty();
            }
            return Optional.of(() -> {
            });
        }
    }
}
