package org.dw.cache.core;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.cache.api.exception.CacheBackendException;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.exception.CacheLockException;
import org.dw.cache.api.exception.CacheRefreshException;
import org.dw.cache.api.exception.CacheSerializationException;
import org.dw.cache.api.exception.QuickCacheException;
import org.dw.cache.api.model.CacheKey;

/**
 * 缓存异常翻译器。
 */
public class CacheFailureTranslator {

    public QuickCacheException toBackend(CacheKey cacheKey, String stage, Throwable failure) {
        if (failure instanceof QuickCacheException quickCacheException) {
            return quickCacheException;
        }
        return new CacheBackendException("缓存后端访问失败", failure, buildContext(cacheKey, stage));
    }

    public QuickCacheException toSerialization(CacheKey cacheKey, String stage, Throwable failure) {
        if (failure instanceof QuickCacheException quickCacheException) {
            return quickCacheException;
        }
        return new CacheSerializationException("缓存序列化失败", failure, buildContext(cacheKey, stage));
    }

    public QuickCacheException toRefresh(CacheKey cacheKey, Throwable failure) {
        if (failure instanceof QuickCacheException quickCacheException) {
            return quickCacheException;
        }
        return new CacheRefreshException("缓存后台刷新失败", failure, buildContext(cacheKey, "refresh"));
    }

    public QuickCacheException toLock(CacheKey cacheKey, Throwable failure) {
        if (failure instanceof QuickCacheException quickCacheException) {
            return quickCacheException;
        }
        return new CacheLockException("缓存分布式锁处理失败", failure, buildContext(cacheKey, "lock"));
    }

    public QuickCacheException toConfiguration(CacheKey cacheKey, String stage, Throwable failure) {
        if (failure instanceof QuickCacheException quickCacheException) {
            return quickCacheException;
        }
        return new CacheConfigurationException("缓存配置或表达式解析失败", failure, buildContext(cacheKey, stage));
    }

    private Map<String, Object> buildContext(CacheKey cacheKey, String stage) {
        Map<String, Object> context = new LinkedHashMap<>();
        if (cacheKey != null) {
            context.put("cacheName", cacheKey.cacheName());
            context.put("entryKey", cacheKey.entryKey());
            context.put("storageKey", cacheKey.toStorageKey());
        }
        context.put("stage", stage);
        return context;
    }

}
