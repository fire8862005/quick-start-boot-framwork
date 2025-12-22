// package quick.start.boot.core.aop.support;
//
// import java.util.concurrent.TimeUnit;
// import java.util.function.Supplier;
//
// import com.github.benmanes.caffeine.cache.Cache;
// import com.github.benmanes.caffeine.cache.Caffeine;
//
// import lombok.extern.slf4j.Slf4j;
//
// @Slf4j
// public class GenericLocalCacheService<K, V> {
//
//     private final Cache<K, V> cache;
//
//     public GenericLocalCacheService(long maximumSize, long expireAfterWriteMinutes) {
//         this.cache = Caffeine.newBuilder()
//             .maximumSize(maximumSize)
//             .expireAfterWrite(expireAfterWriteMinutes, TimeUnit.MINUTES)
//             .build();
//     }
//
//     public V get(K key, Supplier<V> supplier) {
//         return cache.get(key, k -> {
//             log.debug("Cache miss for key: {}", k);
//             V value = supplier.get();
//             if (value != null) {
//                 log.debug("Cached value for key: {}", k);
//             }
//             return value;
//         });
//     }
//
//     public void evict(K key) {
//         cache.invalidate(key);
//         log.debug("Evicted cache for key: {}", key);
//     }
//
//     public void evictAll() {
//         cache.invalidateAll();
//         log.debug("Evicted all cache entries");
//     }
//
//     public long size() {
//         return cache.estimatedSize();
//     }
// }