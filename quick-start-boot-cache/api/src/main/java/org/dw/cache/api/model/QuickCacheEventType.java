package org.dw.cache.api.model;

/**
 * 缓存事件类型。
 */
public enum QuickCacheEventType {
    HIT,
    MISS,
    LOAD,
    PUT,
    EVICT,
    REFRESH,
    FAILURE
}
