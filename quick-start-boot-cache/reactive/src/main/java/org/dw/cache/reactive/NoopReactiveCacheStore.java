package org.dw.cache.reactive;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;

import reactor.core.publisher.Mono;

final class NoopReactiveCacheStore implements ReactiveCacheStore {

    @Override
    public String storeName() {
        return "none-remote";
    }

    @Override
    public Mono<CacheStoreResult> get(String key, CacheValueType<?> type) {
        return Mono.just(CacheStoreResult.miss());
    }

    @Override
    public Mono<Void> put(String key, CacheEntry entry, Duration ttl) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> evict(String key) {
        return Mono.empty();
    }

}
