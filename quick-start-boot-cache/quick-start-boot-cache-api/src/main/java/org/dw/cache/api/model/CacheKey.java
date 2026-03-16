package org.dw.cache.api.model;

import java.util.Objects;

/**
 * 逻辑缓存键。
 */
public record CacheKey(String cacheName, String entryKey, String version) {

    public CacheKey(String cacheName, String entryKey) {
        this(cacheName, entryKey, "");
    }

    public CacheKey {
        Objects.requireNonNull(cacheName, "cacheName cannot be null");
        Objects.requireNonNull(entryKey, "entryKey cannot be null");
        version = version == null ? "" : version;
    }

    public String toStorageKey() {
        if (version.isBlank()) {
            return cacheName + "::" + entryKey;
        }
        return cacheName + "::" + entryKey + "::v" + version;
    }
}
