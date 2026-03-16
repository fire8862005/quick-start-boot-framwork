package org.dw.cache.api.model;

/**
 * 缓存条目包装。
 */
public final class CacheEntry {

    private final Object value;
    private final boolean nullValue;
    private final Long logicalExpireAtMillis;
    private final Long refreshCooldownMillis;
    private final Long lastRefreshAtMillis;

    private CacheEntry(Object value,
                       boolean nullValue,
                       Long logicalExpireAtMillis,
                       Long refreshCooldownMillis,
                       Long lastRefreshAtMillis) {
        this.value = value;
        this.nullValue = nullValue;
        this.logicalExpireAtMillis = logicalExpireAtMillis;
        this.refreshCooldownMillis = refreshCooldownMillis;
        this.lastRefreshAtMillis = lastRefreshAtMillis;
    }

    public static CacheEntry of(Object value) {
        return new CacheEntry(value, false, null, null, null);
    }

    public static CacheEntry nullValue() {
        return new CacheEntry(null, true, null, null, null);
    }

    public CacheEntry withLogicalWindow(long logicalExpireAtMillis, long refreshCooldownMillis, long lastRefreshAtMillis) {
        return new CacheEntry(value, nullValue, logicalExpireAtMillis, refreshCooldownMillis, lastRefreshAtMillis);
    }

    public CacheEntry withRefreshRecorded(long lastRefreshAtMillis) {
        return new CacheEntry(value, nullValue, logicalExpireAtMillis, refreshCooldownMillis, lastRefreshAtMillis);
    }

    public Object getValue() {
        return value;
    }

    public boolean isNullValue() {
        return nullValue;
    }

    public Long getLogicalExpireAtMillis() {
        return logicalExpireAtMillis;
    }

    public Long getRefreshCooldownMillis() {
        return refreshCooldownMillis;
    }

    public Long getLastRefreshAtMillis() {
        return lastRefreshAtMillis;
    }

    public boolean hasLogicalExpiry() {
        return logicalExpireAtMillis != null && logicalExpireAtMillis > 0;
    }

    public boolean isLogicalExpired(long now) {
        return hasLogicalExpiry() && now >= logicalExpireAtMillis;
    }

    public boolean canRefresh(long now) {
        if (!hasLogicalExpiry()) {
            return false;
        }
        if (refreshCooldownMillis == null || refreshCooldownMillis <= 0) {
            return true;
        }
        if (lastRefreshAtMillis == null || lastRefreshAtMillis <= 0) {
            return true;
        }
        return now - lastRefreshAtMillis >= refreshCooldownMillis;
    }
}
