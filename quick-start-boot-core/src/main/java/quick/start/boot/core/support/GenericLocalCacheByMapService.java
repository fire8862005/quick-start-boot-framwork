package quick.start.boot.core.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import lombok.extern.slf4j.Slf4j;

/**
 * 通用本地缓存服务（线程安全、Spring 管理、泛型支持）
 * <p>
 * GenericLocalCacheByMapService - 全局缓存管理器，用于缓存远程调用信息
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
public class GenericLocalCacheByMapService<K, V> {

    private final Map<K, V> cache = new ConcurrentHashMap<>();

    // ✅ 修正：值类型为 Object（锁对象）
    private final Map<K, Object> lockMap = new ConcurrentHashMap<>();

    private static final Object NULL_PLACEHOLDER = new Object();

    @SuppressWarnings("unchecked")
    public V get(K key, Supplier<V> supplier) {
        // 快速路径：缓存命中
        V cached = cache.get(key);
        if (cached == NULL_PLACEHOLDER) {
            return null;
        }
        if (cached != null) {
            log.debug("Cache hit for key: {}", key);
            return cached;
        }

        // 获取该 key 对应的锁对象（保证同一 key 共享同一把锁）
        Object lock = lockMap.computeIfAbsent(key, k -> new Object());

        synchronized (lock) {
            // 双重检查：可能其他线程已加载
            cached = cache.get(key);
            if (cached != null) {
                log.debug("Cache hit after locking for key: {}", key);
                return cached;
            }

            // 真正加载数据
            log.debug("Cache miss, calling remote service for key: {}", key);
            V value = supplier.get();

            // 缓存非 null 值
            if (value != null) {
                cache.put(key, value);
                log.debug("Cached value for key: {}", key);
            }
            else {
                cache.put(key, (V) NULL_PLACEHOLDER);
            }

            return value;
        }
    }

    public void evict(K key) {
        cache.remove(key);
        lockMap.remove(key); // ✅ 同时清理锁对象，避免内存泄漏
        log.debug("Evicted cache and lock for key: {}", key);
    }

    public void evictAll() {
        int sizeBefore = cache.size();
        cache.clear();
        lockMap.clear(); // ✅ 清理所有锁
        log.debug("Evicted all cache entries ({} entries)", sizeBefore);
    }

    public int size() {
        return cache.size();
    }

}
