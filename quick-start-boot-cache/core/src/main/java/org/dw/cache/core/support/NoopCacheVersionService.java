package org.dw.cache.core.support;

import org.dw.cache.api.port.CacheVersionService;

/**
 * 空实现缓存版本服务。
 */
public class NoopCacheVersionService implements CacheVersionService {

    @Override
    public String currentVersion(String cacheName, String entryKey) {
        return "";
    }

    @Override
    public String nextVersion(String cacheName, String entryKey) {
        return "";
    }
}
