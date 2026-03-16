package org.dw.cache.api.port;

/**
 * 缓存版本服务端口。
 */
public interface CacheVersionService {

    String currentVersion(String cacheName, String entryKey);

    String nextVersion(String cacheName, String entryKey);
}
