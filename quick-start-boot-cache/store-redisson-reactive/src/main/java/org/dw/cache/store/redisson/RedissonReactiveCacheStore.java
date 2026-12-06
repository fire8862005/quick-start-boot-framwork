package org.dw.cache.store.redisson;

import java.time.Duration;
import java.util.List;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.reactive.ReactiveCacheStore;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.ByteArrayCodec;

import reactor.core.publisher.Mono;

/**
 * 原生 Redisson 响应式缓存存储。
 */
public final class RedissonReactiveCacheStore implements ReactiveCacheStore {

    private final RedissonClient client;

    private final CacheCodec codec;

    public RedissonReactiveCacheStore(RedissonClient client, CacheCodec codec) {
        this.client = client;
        this.codec = codec;
    }

    @Override
    public String storeName() {
        return "redisson-reactive";
    }

    @Override
    public Mono<CacheStoreResult> get(String key, CacheValueType<?> type) {
        return client.reactive()
            .getScript(ByteArrayCodec.INSTANCE)
            .<List<Object>>eval(RScript.Mode.READ_ONLY, RedissonCacheStore.READ_WITH_TTL_SCRIPT,
                    RScript.ReturnType.MULTI, List.of(key))
            .map(result -> {
                if (result.size() < 2 || !(result.get(0) instanceof byte[] bytes)) {
                    return CacheStoreResult.miss();
                }
                long ttl = RedissonCacheStore.parseTtl(result.get(1));
                return ttl <= 0 ? CacheStoreResult.miss()
                        : CacheStoreResult.hit(codec.decode(bytes, type), Duration.ofMillis(ttl));
            })
            .defaultIfEmpty(CacheStoreResult.miss());
    }

    @Override
    public Mono<Void> put(String key, CacheEntry entry, Duration ttl) {
        return client.reactive().<byte[]>getBucket(key, ByteArrayCodec.INSTANCE).set(codec.encode(entry), ttl);
    }

    @Override
    public Mono<Void> evict(String key) {
        return client.reactive().getBucket(key, ByteArrayCodec.INSTANCE).delete().then();
    }

}
