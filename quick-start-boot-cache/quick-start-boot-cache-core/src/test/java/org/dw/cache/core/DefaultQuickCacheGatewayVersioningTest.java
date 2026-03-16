package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.CacheVersionService;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.junit.jupiter.api.Test;

class DefaultQuickCacheGatewayVersioningTest {

    @Test
    void shouldUseVersionedStorageKeyWhenPolicyEnablesVersioning() {
        InMemoryCacheStore store = new InMemoryCacheStore();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("versioned")
                .timeToLive(Duration.ofMinutes(5))
                .versioningEnabled(true)
                .build();
        CachePolicyResolver policyResolver = new CachePolicyResolver(Map.of("versioned", policy));
        CacheFailureTranslator translator = new CacheFailureTranslator();
        CacheFailureHandler failureHandler = failure -> {
        };
        QuickCacheEventPublisher eventPublisher = event -> {
        };
        CacheReadCoordinator readCoordinator = new CacheReadCoordinator(store, null, null, failureHandler, eventPublisher, translator);
        CacheWriteCoordinator writeCoordinator = new CacheWriteCoordinator(store, null, null, failureHandler, eventPublisher, translator, "test-instance");
        DefaultQuickCacheGateway gateway = new DefaultQuickCacheGateway(policyResolver, readCoordinator, writeCoordinator,
                new CacheRefreshCoordinator(failureHandler, eventPublisher, translator, new java.util.concurrent.ScheduledThreadPoolExecutor(1), null),
                new SingleFlightService(),
                new IncrementingVersionService());

        gateway.put(new QuickCachePutRequest<>(new CacheKey("user", "42"), "versioned", "payload"));

        assertThat(store.entries).containsKey("user::42::v1");
        assertThat(gateway.get(new QuickCacheGetRequest<>(new CacheKey("user", "42"), "versioned", String.class)))
                .contains("payload");
    }

    private static final class InMemoryCacheStore implements CacheStore {
        private final Map<String, CacheEntry> entries = new HashMap<>();

        @Override
        public String storeName() {
            return "memory";
        }

        @Override
        public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
            CacheEntry entry = entries.get(storageKey);
            return entry == null ? Optional.empty() : Optional.of(new CacheStoreValue(entry, Duration.ofMinutes(1)));
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
            entries.put(storageKey, entry);
        }

        @Override
        public void evict(String storageKey) {
            entries.remove(storageKey);
        }
    }

    private static final class IncrementingVersionService implements CacheVersionService {
        private int version = 0;

        @Override
        public String currentVersion(String cacheName, String entryKey) {
            return version == 0 ? "" : String.valueOf(version);
        }

        @Override
        public String nextVersion(String cacheName, String entryKey) {
            version++;
            return String.valueOf(version);
        }
    }
}
