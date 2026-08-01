package org.dw.cache.api.model;

/**
 * 缓存条目。
 * <p>
 * 条目只保存值语义和时间边界，刷新抑制由独立协调器维护，避免把进程级状态写入远程缓存。
 */
public final class CacheEntry {

    private final Object value;

    private final boolean nullValue;

    private final long createdAtMillis;

    private final Long logicalExpireAtMillis;

    private CacheEntry(Object value, boolean nullValue, long createdAtMillis, Long logicalExpireAtMillis) {
        this.value = value;
        this.nullValue = nullValue;
        this.createdAtMillis = createdAtMillis;
        this.logicalExpireAtMillis = logicalExpireAtMillis;
    }

    public static CacheEntry of(Object value) {
        return of(value, System.currentTimeMillis());
    }

    public static CacheEntry of(Object value, long createdAtMillis) {
        return new CacheEntry(value, false, createdAtMillis, null);
    }

    public static CacheEntry nullValue() {
        return nullValue(System.currentTimeMillis());
    }

    public static CacheEntry nullValue(long createdAtMillis) {
        return new CacheEntry(null, true, createdAtMillis, null);
    }

    public CacheEntry withLogicalExpiry(long logicalExpireAtMillis) {
        return new CacheEntry(value, nullValue, createdAtMillis, logicalExpireAtMillis);
    }

    public Object getValue() {
        return value;
    }

    public boolean isNullValue() {
        return nullValue;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public Long getLogicalExpireAtMillis() {
        return logicalExpireAtMillis;
    }

    public boolean hasLogicalExpiry() {
        return logicalExpireAtMillis != null && logicalExpireAtMillis > 0;
    }

    public boolean isLogicalExpired(long now) {
        return hasLogicalExpiry() && now >= logicalExpireAtMillis;
    }

}
