package org.dw.cache.api.model;

import java.time.Duration;
import java.util.Objects;

/**
 * 命名缓存策略定义。
 */
public final class CachePolicyDefinition {

    private final String name;

    private final Duration timeToLive;

    private final Duration nullValueTimeToLive;

    private final Duration logicalExpireAfter;

    private final Duration refreshCooldown;

    private final Duration loadTimeout;

    private final Duration singleFlightTimeout;

    private final Duration leaseTime;

    private final Duration leaseRenewInterval;

    private final Duration leaseAcquireTimeout;

    private final int maximumInflight;

    private final boolean cacheNullValues;

    private final boolean localEnabled;

    private final boolean remoteEnabled;

    private final boolean invalidationEnabled;

    private CachePolicyDefinition(Builder builder) {
        name = builder.name;
        timeToLive = builder.timeToLive;
        nullValueTimeToLive = builder.nullValueTimeToLive;
        logicalExpireAfter = builder.logicalExpireAfter;
        refreshCooldown = builder.refreshCooldown;
        loadTimeout = builder.loadTimeout;
        singleFlightTimeout = builder.singleFlightTimeout;
        leaseTime = builder.leaseTime;
        leaseRenewInterval = builder.leaseRenewInterval;
        leaseAcquireTimeout = builder.leaseAcquireTimeout;
        maximumInflight = builder.maximumInflight;
        cacheNullValues = builder.cacheNullValues;
        localEnabled = builder.localEnabled;
        remoteEnabled = builder.remoteEnabled;
        invalidationEnabled = builder.invalidationEnabled;
        validate();
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    private void validate() {
        requirePositive(timeToLive, "缓存有效期");
        requirePositive(nullValueTimeToLive, "空值缓存有效期");
        requireNonNegative(logicalExpireAfter, "逻辑过期时间");
        requirePositive(refreshCooldown, "刷新冷却时间");
        requirePositive(loadTimeout, "回源超时时间");
        requirePositive(singleFlightTimeout, "并发合并超时时间");
        requirePositive(leaseTime, "租约时间");
        requirePositive(leaseRenewInterval, "租约续期间隔");
        requirePositive(leaseAcquireTimeout, "租约获取超时时间");
        if (remoteEnabled) {
            if (leaseRenewInterval.multipliedBy(2).compareTo(leaseTime) >= 0) {
                throw new IllegalArgumentException("租约续期间隔必须小于租约时间的一半");
            }
            if (loadTimeout.compareTo(leaseRenewInterval) <= 0) {
                throw new IllegalArgumentException("回源超时时间必须大于租约续期间隔");
            }
        }
        if (maximumInflight <= 0) {
            throw new IllegalArgumentException("并发合并容量必须大于零");
        }
    }

    private static void requirePositive(Duration value, String name) {
        Objects.requireNonNull(value, name + "不能为空");
        if (value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + "必须大于零");
        }
    }

    private static void requireNonNegative(Duration value, String name) {
        Objects.requireNonNull(value, name + "不能为空");
        if (value.isNegative()) {
            throw new IllegalArgumentException(name + "不能小于零");
        }
    }

    public String getName() {
        return name;
    }

    public Duration getTimeToLive() {
        return timeToLive;
    }

    public Duration getNullValueTimeToLive() {
        return nullValueTimeToLive;
    }

    public Duration getLogicalExpireAfter() {
        return logicalExpireAfter;
    }

    public Duration getRefreshCooldown() {
        return refreshCooldown;
    }

    public Duration getLoadTimeout() {
        return loadTimeout;
    }

    public Duration getSingleFlightTimeout() {
        return singleFlightTimeout;
    }

    public Duration getLeaseTime() {
        return leaseTime;
    }

    public Duration getLeaseRenewInterval() {
        return leaseRenewInterval;
    }

    public Duration getLeaseAcquireTimeout() {
        return leaseAcquireTimeout;
    }

    public int getMaximumInflight() {
        return maximumInflight;
    }

    public boolean isCacheNullValues() {
        return cacheNullValues;
    }

    public boolean isLocalEnabled() {
        return localEnabled;
    }

    public boolean isRemoteEnabled() {
        return remoteEnabled;
    }

    public boolean isInvalidationEnabled() {
        return invalidationEnabled;
    }

    public static final class Builder {

        private final String name;

        private Duration timeToLive = Duration.ofMinutes(10);

        private Duration nullValueTimeToLive = Duration.ofSeconds(30);

        private Duration logicalExpireAfter = Duration.ZERO;

        private Duration refreshCooldown = Duration.ofSeconds(30);

        private Duration loadTimeout = Duration.ofSeconds(30);

        private Duration singleFlightTimeout = Duration.ofSeconds(30);

        private Duration leaseTime = Duration.ofSeconds(10);

        private Duration leaseRenewInterval = Duration.ofSeconds(3);

        private Duration leaseAcquireTimeout = Duration.ofSeconds(5);

        private int maximumInflight = 10_000;

        private boolean cacheNullValues = true;

        private boolean localEnabled = true;

        private boolean remoteEnabled;

        private boolean invalidationEnabled;

        private Builder(String name) {
            this.name = Objects.requireNonNull(name, "策略名称不能为空");
        }

        public Builder timeToLive(Duration value) {
            timeToLive = value;
            return this;
        }

        public Builder nullValueTimeToLive(Duration value) {
            nullValueTimeToLive = value;
            return this;
        }

        public Builder logicalExpireAfter(Duration value) {
            logicalExpireAfter = value;
            return this;
        }

        public Builder refreshCooldown(Duration value) {
            refreshCooldown = value;
            return this;
        }

        public Builder loadTimeout(Duration value) {
            loadTimeout = value;
            return this;
        }

        public Builder singleFlightTimeout(Duration value) {
            singleFlightTimeout = value;
            return this;
        }

        public Builder leaseTime(Duration value) {
            leaseTime = value;
            return this;
        }

        public Builder leaseRenewInterval(Duration value) {
            leaseRenewInterval = value;
            return this;
        }

        public Builder leaseAcquireTimeout(Duration value) {
            leaseAcquireTimeout = value;
            return this;
        }

        public Builder maximumInflight(int value) {
            maximumInflight = value;
            return this;
        }

        public Builder cacheNullValues(boolean value) {
            cacheNullValues = value;
            return this;
        }

        public Builder localEnabled(boolean value) {
            localEnabled = value;
            return this;
        }

        public Builder remoteEnabled(boolean value) {
            remoteEnabled = value;
            return this;
        }

        public Builder invalidationEnabled(boolean value) {
            invalidationEnabled = value;
            return this;
        }

        public CachePolicyDefinition build() {
            return new CachePolicyDefinition(this);
        }

    }

}
