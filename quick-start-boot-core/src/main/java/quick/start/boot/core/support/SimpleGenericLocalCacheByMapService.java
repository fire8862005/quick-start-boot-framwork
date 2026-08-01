package quick.start.boot.core.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import lombok.extern.slf4j.Slf4j;

/**
 * 通用本地缓存服务（线程安全、Spring 管理、泛型支持）
 * <p>
 * SimpleGenericLocalCacheByMapService - 全局缓存管理器，用于缓存远程调用信息
 *
 * <p>
 * 避免多次调用RPC 接口获取同一标识符的数据
 *
 * <p>
 * 使用方式：Spring Configuration + @Bean 注册本类
 *
 * @param <K> 缓存键类型
 * @param <V> 缓存值类型
 *
 * <p>
 * change history:
 *
 */
@Slf4j
public class SimpleGenericLocalCacheByMapService<K, V> {

    private final Map<K, V> cache = new ConcurrentHashMap<>();

    /**
     * 获取缓存值（缓存未命中时通过 supplier 加载）
     * @param key 缓存键
     * @param supplier 数据加载器（仅在缓存未命中时调用）
     * @return 缓存值，可能为 null
     */
    public V get(K key, Supplier<V> supplier) {
        return cache.computeIfAbsent(key, k -> {
            log.debug("Cache miss for key: {}", k);
            V value = supplier.get();
            if (value != null) {
                log.debug("Cached value for key: {}", k);
            }
            return value;
        });
    }

    /**
     * 清除指定键的缓存
     */
    public void evict(K key) {
        cache.remove(key);
        log.debug("Evicted cache for key: {}", key);
    }

    /**
     * 清除所有缓存
     */
    public void evictAll() {
        int sizeBefore = cache.size();
        cache.clear();
        log.debug("Evicted all cache entries ({} entries)", sizeBefore);
    }

    /**
     * 获取当前缓存大小
     */
    public int size() {
        return cache.size();
    }

}
