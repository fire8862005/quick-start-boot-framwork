package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

class CacheReadCoordinatorTest {

    @Test
    void shouldBackfillLocalStoreWithRemoteRemainingTtl() {
        RecordingStore local = new RecordingStore(CacheStoreResult.miss());
        CacheStore remote = new RecordingStore(CacheStoreResult.hit(CacheEntry.of("payload"), Duration.ofSeconds(3)));
        CacheReadCoordinator coordinator = new CacheReadCoordinator(local, remote, failure -> {
        }, event -> {
        }, new CacheFailureTranslator());

        var result = coordinator.read(
                new QuickCacheGetRequest<>(new CacheKey("user", "1"), "default", CacheValueType.of(String.class)),
                CachePolicyDefinition.builder("default").remoteEnabled(true).build());

        assertThat(result.value()).isEqualTo("payload");
        assertThat(local.writtenTtl).isEqualTo(Duration.ofSeconds(3));
    }

    private static final class RecordingStore implements CacheStore {

        private final CacheStoreResult result;

        private Duration writtenTtl;

        private RecordingStore(CacheStoreResult result) {
            this.result = result;
        }

        @Override
        public String storeName() {
            return "test";
        }

        @Override
        public CacheStoreResult get(String key, CacheValueType<?> type) {
            return result;
        }

        @Override
        public void put(String key, CacheEntry entry, Duration ttl) {
            writtenTtl = ttl;
        }

        @Override
        public void evict(String key) {
        }

    }

}
