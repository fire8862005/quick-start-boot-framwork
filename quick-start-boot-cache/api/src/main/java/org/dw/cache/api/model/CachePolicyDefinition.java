package org.dw.cache.api.model;

import java.time.Duration;

/**
 * 命名缓存策略定义。
 */
public final class CachePolicyDefinition {

    private final String name;
    private final Duration timeToLive;
    private final Duration nullValueTimeToLive;
    private final Duration logicalExpireAfter;
    private final Duration refreshCooldown;
    private final Duration lockWaitTime;
    private final Duration lockLeaseTime;
    private final boolean cacheNullValues;
    private final boolean localEnabled;
    private final boolean remoteEnabled;
    private final boolean distributedLockEnabled;
    private final boolean invalidationEnabled;
    private final boolean versioningEnabled;

    private CachePolicyDefinition(Builder builder) {
        this.name = builder.name;
        this.timeToLive = builder.timeToLive;
        this.nullValueTimeToLive = builder.nullValueTimeToLive;
        this.logicalExpireAfter = builder.logicalExpireAfter;
        this.refreshCooldown = builder.refreshCooldown;
        this.lockWaitTime = builder.lockWaitTime;
        this.lockLeaseTime = builder.lockLeaseTime;
        this.cacheNullValues = builder.cacheNullValues;
        this.localEnabled = builder.localEnabled;
        this.remoteEnabled = builder.remoteEnabled;
        this.distributedLockEnabled = builder.distributedLockEnabled;
        this.invalidationEnabled = builder.invalidationEnabled;
        this.versioningEnabled = builder.versioningEnabled;
    }

    public static Builder builder(String name) {
        return new Builder(name);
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

    public Duration getLockWaitTime() {
        return lockWaitTime;
    }

    public Duration getLockLeaseTime() {
        return lockLeaseTime;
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

    public boolean isDistributedLockEnabled() {
        return distributedLockEnabled;
    }

    public boolean isInvalidationEnabled() {
        return invalidationEnabled;
    }

    public boolean isVersioningEnabled() {
        return versioningEnabled;
    }

    public static final class Builder {
        private final String name;
        private Duration timeToLive = Duration.ofMinutes(10);
        private Duration nullValueTimeToLive = Duration.ofSeconds(30);
        private Duration logicalExpireAfter = Duration.ZERO;
        private Duration refreshCooldown = Duration.ofSeconds(30);
        private Duration lockWaitTime = Duration.ofSeconds(1);
        private Duration lockLeaseTime = Duration.ofSeconds(5);
        private boolean cacheNullValues = true;
        private boolean localEnabled = true;
        private boolean remoteEnabled = true;
        private boolean distributedLockEnabled = true;
        private boolean invalidationEnabled = true;
        private boolean versioningEnabled = false;

        private Builder(String name) {
            this.name = name;
        }

        public Builder timeToLive(Duration timeToLive) {
            this.timeToLive = timeToLive;
            return this;
        }

        public Builder nullValueTimeToLive(Duration nullValueTimeToLive) {
            this.nullValueTimeToLive = nullValueTimeToLive;
            return this;
        }

        public Builder logicalExpireAfter(Duration logicalExpireAfter) {
            this.logicalExpireAfter = logicalExpireAfter;
            return this;
        }

        public Builder refreshCooldown(Duration refreshCooldown) {
            this.refreshCooldown = refreshCooldown;
            return this;
        }

        public Builder lockWaitTime(Duration lockWaitTime) {
            this.lockWaitTime = lockWaitTime;
            return this;
        }

        public Builder lockLeaseTime(Duration lockLeaseTime) {
            this.lockLeaseTime = lockLeaseTime;
            return this;
        }

        public Builder cacheNullValues(boolean cacheNullValues) {
            this.cacheNullValues = cacheNullValues;
            return this;
        }

        public Builder localEnabled(boolean localEnabled) {
            this.localEnabled = localEnabled;
            return this;
        }

        public Builder remoteEnabled(boolean remoteEnabled) {
            this.remoteEnabled = remoteEnabled;
            return this;
        }

        public Builder distributedLockEnabled(boolean distributedLockEnabled) {
            this.distributedLockEnabled = distributedLockEnabled;
            return this;
        }

        public Builder invalidationEnabled(boolean invalidationEnabled) {
            this.invalidationEnabled = invalidationEnabled;
            return this;
        }

        public Builder versioningEnabled(boolean versioningEnabled) {
            this.versioningEnabled = versioningEnabled;
            return this;
        }

        public CachePolicyDefinition build() {
            return new CachePolicyDefinition(this);
        }
    }
}
