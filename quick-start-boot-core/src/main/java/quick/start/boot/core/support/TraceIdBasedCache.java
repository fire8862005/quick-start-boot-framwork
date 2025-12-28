package quick.start.boot.core.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.slf4j.MDC;

import lombok.extern.slf4j.Slf4j;

/**
 * 基于TraceId的缓存实现
 * 适用于请求级别的数据收集信息缓存
 */
@Slf4j
public class TraceIdBasedCache {
    
    // 使用ConcurrentHashMap存储traceId到缓存数据的映射
    private static final ConcurrentHashMap<String, Map<String, Object>> traceIdCache = new ConcurrentHashMap<>();

    /**
     * 获取基于当前MDC中traceId缓存的数据收集信息
     * 
     * @param cacheKey 缓存数据的键
     * @param dataLoader 数据加载器函数
     * @return 缓存的数据
     */
    @SuppressWarnings("unchecked")
    public static <T> T getCachedDataWithCurrentTraceId(
            String cacheKey,
            Function<String, T> dataLoader) {
        
        String traceId = MDC.get("traceId");
        if (traceId == null) {
            // 如果没有traceId，直接调用原始方法，不进行缓存
            return dataLoader.apply(null);
        }
        
        // 获取或创建该traceId的缓存映射
        Map<String, Object> requestCache = traceIdCache.computeIfAbsent(traceId, k -> new ConcurrentHashMap<>());
        
        // 检查缓存中是否存在指定键的数据
        T cachedData = (T) requestCache.get(cacheKey);
        if (cachedData != null) {
            log.info("Getting cached data with key: {}-{}, hit=true", traceId, cacheKey);
            return cachedData;
        }
        log.info("Getting cached data with key: {}-{}, hit=false", traceId, cacheKey);
        // 如果缓存中不存在，则加载数据并放入缓存
        T loadedData = dataLoader.apply(traceId);
        requestCache.put(cacheKey, loadedData);
        
        return loadedData;
    }
    
    /**
     * 清除指定traceId的缓存
     * 
     * @param traceId 跟踪ID
     */
    public static void evictTraceIdCache(String traceId) {
        if (traceId != null) {
            traceIdCache.remove(traceId);
        }
    }
    
    /**
     * 清除所有缓存
     */
    public static void evictAllCache() {
        traceIdCache.clear();
    }
    
    /**
     * 清除当前traceId的缓存
     */
    public static void evictCurrentTraceIdCache() {
        String traceId = MDC.get("traceId");
        if (traceId != null) {
            traceIdCache.remove(traceId);
        }
    }

    /**
     * 检查指定traceId是否存在缓存
     */
    public static boolean isCached(String traceId) {
        return traceId != null && traceIdCache.containsKey(traceId);
    }

    /**
     * 检查指定traceId和缓存键的数据是否已缓存
     * 
     * @param traceId 跟踪ID
     * @param cacheKey 缓存键
     * @return 如果已缓存返回true，否则返回false
     */
    public static boolean isCached(String traceId, String cacheKey) {
        if (traceId == null || cacheKey == null) {
            return false;
        }
        
        Map<String, Object> requestCache = traceIdCache.get(traceId);
        return requestCache != null && requestCache.containsKey(cacheKey);
    }
    
    /**
     * 获取缓存大小
     * 
     * @return 缓存中的traceId数量
     */
    public static int getCacheSize() {
        return traceIdCache.size();
    }
    
    /**
     * 获取指定traceId缓存的大小
     * 
     * @param traceId 跟踪ID
     * @return 指定traceId缓存中的条目数
     */
    public static int getTraceIdCacheSize(String traceId) {
        if (traceId == null) {
            return 0;
        }
        
        Map<String, Object> requestCache = traceIdCache.get(traceId);
        return requestCache != null ? requestCache.size() : 0;
    }
}