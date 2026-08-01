package org.dw.cache.reactive;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;

import reactor.core.publisher.Mono;

/** 响应式缓存存储端口。 */
public interface ReactiveCacheStore {

    String storeName();

    Mono<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType);

    Mono<Void> put(String storageKey, CacheEntry entry, Duration ttl);

    Mono<Void> evict(String storageKey);

}
