package org.dw.cache.store.redisson;

import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.api.port.RemoteCacheStore;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.ByteArrayCodec;

/**
 * 基于 Redisson 的远程缓存存储。
 * <p>
 * 作为 L2 远程层实现，除了存取值本身，还负责把 Redis 剩余 TTL 准确反馈给上层协调器。
 */
public class RedissonCacheStore implements RemoteCacheStore {

    static final String READ_WITH_TTL_SCRIPT = "local value = redis.call('get', KEYS[1]); "
            + "if not value then return nil end; return {value, redis.call('pttl', KEYS[1])}";

    private final RedissonClient redissonClient;

    private final CacheCodec cacheCodec;

    public RedissonCacheStore(RedissonClient redissonClient, CacheCodec cacheCodec) {
        this.redissonClient = redissonClient;
        this.cacheCodec = cacheCodec;
    }

    @Override
    public String storeName() {
        return "redisson";
    }

    @Override
    public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
        List<Object> result = redissonClient.getScript(ByteArrayCodec.INSTANCE)
            .eval(RScript.Mode.READ_ONLY, READ_WITH_TTL_SCRIPT, RScript.ReturnType.MULTI, List.of(storageKey));
        if (result == null || result.size() < 2 || !(result.get(0) instanceof byte[] bytes)) {
            return CacheStoreResult.miss();
        }
        long ttlMillis = parseTtl(result.get(1));
        if (ttlMillis <= 0) {
            return CacheStoreResult.miss();
        }
        return CacheStoreResult.hit(cacheCodec.decode(bytes, valueType), Duration.ofMillis(ttlMillis));
    }

    static long parseTtl(Object value) {
        if (value instanceof Number number)
            return number.longValue();
        if (value instanceof byte[] bytes)
            return Long.parseLong(new String(bytes, StandardCharsets.UTF_8));
        return Long.parseLong(String.valueOf(value));
    }

    @Override
    public void put(String storageKey, CacheEntry entry, Duration ttl) {
        // 数据始终以原始字节协议写入；若使用 Redisson 默认 Codec，会在 JSON 字节外再包一层编码，Lua GET 后无法直接解码。
        RBucket<byte[]> bucket = redissonClient.getBucket(storageKey, ByteArrayCodec.INSTANCE);
        byte[] bytes = cacheCodec.encode(entry);
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            bucket.set(bytes);
            return;
        }
        bucket.set(bytes, ttl);
    }

    @Override
    public void evict(String storageKey) {
        redissonClient.getBucket(storageKey, ByteArrayCodec.INSTANCE).delete();
    }

}
