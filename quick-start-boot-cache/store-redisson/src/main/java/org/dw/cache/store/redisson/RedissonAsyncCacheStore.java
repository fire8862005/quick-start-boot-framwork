package org.dw.cache.store.redisson;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheCodec;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.ByteArrayCodec;

/** 原生 Redisson 异步缓存存储。 */
public final class RedissonAsyncCacheStore implements AsyncCacheStore {

    private final RedissonClient client;

    private final CacheCodec codec;

    public RedissonAsyncCacheStore(RedissonClient client, CacheCodec codec) {
        this.client = client;
        this.codec = codec;
    }

    @Override
    public String storeName() {
        return "redisson-async";
    }

    @Override
    public CompletionStage<CacheStoreResult> get(String key, CacheValueType<?> type) {
        return client.getScript(ByteArrayCodec.INSTANCE)
            .<List<Object>>evalAsync(RScript.Mode.READ_ONLY, RedissonCacheStore.READ_WITH_TTL_SCRIPT,
                    RScript.ReturnType.MULTI, List.of(key))
            .thenApply(result -> {
                if (result == null || result.size() < 2 || !(result.get(0) instanceof byte[] bytes)) {
                    return CacheStoreResult.miss();
                }
                long ttl = RedissonCacheStore.parseTtl(result.get(1));
                return ttl <= 0 ? CacheStoreResult.miss()
                        : CacheStoreResult.hit(codec.decode(bytes, type), Duration.ofMillis(ttl));
            });
    }

    @Override
    public CompletionStage<Void> put(String key, CacheEntry entry, Duration ttl) {
        byte[] bytes = codec.encode(entry);
        return client.<byte[]>getBucket(key, ByteArrayCodec.INSTANCE).setAsync(bytes, ttl);
    }

    @Override
    public CompletionStage<Void> evict(String key) {
        return client.getBucket(key, ByteArrayCodec.INSTANCE).deleteAsync().thenApply(ignored -> null);
    }

}
