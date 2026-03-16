package org.dw.cache.autoconfigure.config;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * QuickCache 配置模型。
 */
@ConfigurationProperties(prefix = "quick.cache")
public class QuickCacheProperties {

    private boolean enabled = true;
    private String instanceId = UUID.randomUUID().toString();
    private int refreshExecutorThreads = 2;
    private Map<String, PolicyProperties> policies = defaultPolicies();
    private ProvidersProperties providers = new ProvidersProperties();
    private ResilienceProperties resilience = new ResilienceProperties();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    public int getRefreshExecutorThreads() {
        return refreshExecutorThreads;
    }

    public void setRefreshExecutorThreads(int refreshExecutorThreads) {
        this.refreshExecutorThreads = refreshExecutorThreads;
    }

    public Map<String, PolicyProperties> getPolicies() {
        return policies;
    }

    public void setPolicies(Map<String, PolicyProperties> policies) {
        this.policies = policies;
    }

    public ProvidersProperties getProviders() {
        return providers;
    }

    public void setProviders(ProvidersProperties providers) {
        this.providers = providers;
    }

    public ResilienceProperties getResilience() {
        return resilience;
    }

    public void setResilience(ResilienceProperties resilience) {
        this.resilience = resilience;
    }

    private static Map<String, PolicyProperties> defaultPolicies() {
        Map<String, PolicyProperties> policies = new LinkedHashMap<>();
        policies.put("default", new PolicyProperties());
        return policies;
    }

    public static class PolicyProperties {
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

        public Duration getTimeToLive() {
            return timeToLive;
        }

        public void setTimeToLive(Duration timeToLive) {
            this.timeToLive = timeToLive;
        }

        public Duration getNullValueTimeToLive() {
            return nullValueTimeToLive;
        }

        public void setNullValueTimeToLive(Duration nullValueTimeToLive) {
            this.nullValueTimeToLive = nullValueTimeToLive;
        }

        public Duration getLogicalExpireAfter() {
            return logicalExpireAfter;
        }

        public void setLogicalExpireAfter(Duration logicalExpireAfter) {
            this.logicalExpireAfter = logicalExpireAfter;
        }

        public Duration getRefreshCooldown() {
            return refreshCooldown;
        }

        public void setRefreshCooldown(Duration refreshCooldown) {
            this.refreshCooldown = refreshCooldown;
        }

        public Duration getLockWaitTime() {
            return lockWaitTime;
        }

        public void setLockWaitTime(Duration lockWaitTime) {
            this.lockWaitTime = lockWaitTime;
        }

        public Duration getLockLeaseTime() {
            return lockLeaseTime;
        }

        public void setLockLeaseTime(Duration lockLeaseTime) {
            this.lockLeaseTime = lockLeaseTime;
        }

        public boolean isCacheNullValues() {
            return cacheNullValues;
        }

        public void setCacheNullValues(boolean cacheNullValues) {
            this.cacheNullValues = cacheNullValues;
        }

        public boolean isLocalEnabled() {
            return localEnabled;
        }

        public void setLocalEnabled(boolean localEnabled) {
            this.localEnabled = localEnabled;
        }

        public boolean isRemoteEnabled() {
            return remoteEnabled;
        }

        public void setRemoteEnabled(boolean remoteEnabled) {
            this.remoteEnabled = remoteEnabled;
        }

        public boolean isDistributedLockEnabled() {
            return distributedLockEnabled;
        }

        public void setDistributedLockEnabled(boolean distributedLockEnabled) {
            this.distributedLockEnabled = distributedLockEnabled;
        }

        public boolean isInvalidationEnabled() {
            return invalidationEnabled;
        }

        public void setInvalidationEnabled(boolean invalidationEnabled) {
            this.invalidationEnabled = invalidationEnabled;
        }

        public boolean isVersioningEnabled() {
            return versioningEnabled;
        }

        public void setVersioningEnabled(boolean versioningEnabled) {
            this.versioningEnabled = versioningEnabled;
        }
    }

    public static class ProvidersProperties {
        private ProviderRefProperties local = new ProviderRefProperties("caffeine");
        private ProviderRefProperties remote = new ProviderRefProperties("redisson");
        private CaffeineProperties caffeine = new CaffeineProperties();
        private RedissonProperties redisson = new RedissonProperties();

        public ProviderRefProperties getLocal() {
            return local;
        }

        public void setLocal(ProviderRefProperties local) {
            this.local = local;
        }

        public ProviderRefProperties getRemote() {
            return remote;
        }

        public void setRemote(ProviderRefProperties remote) {
            this.remote = remote;
        }

        public CaffeineProperties getCaffeine() {
            return caffeine;
        }

        public void setCaffeine(CaffeineProperties caffeine) {
            this.caffeine = caffeine;
        }

        public RedissonProperties getRedisson() {
            return redisson;
        }

        public void setRedisson(RedissonProperties redisson) {
            this.redisson = redisson;
        }
    }

    public static class ProviderRefProperties {
        private String type;

        public ProviderRefProperties() {
        }

        public ProviderRefProperties(String type) {
            this.type = type;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }
    }

    public static class CaffeineProperties {
        private long maximumSize = 20_000L;
        private Duration expireAfterWrite = Duration.ofMinutes(10);

        public long getMaximumSize() {
            return maximumSize;
        }

        public void setMaximumSize(long maximumSize) {
            this.maximumSize = maximumSize;
        }

        public Duration getExpireAfterWrite() {
            return expireAfterWrite;
        }

        public void setExpireAfterWrite(Duration expireAfterWrite) {
            this.expireAfterWrite = expireAfterWrite;
        }
    }

    public static class RedissonProperties {
        private String invalidationTopic = "quick-cache:invalidate";

        public String getInvalidationTopic() {
            return invalidationTopic;
        }

        public void setInvalidationTopic(String invalidationTopic) {
            this.invalidationTopic = invalidationTopic;
        }
    }

    public static class ResilienceProperties {
        private boolean enabled = true;
        private boolean strict = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isStrict() {
            return strict;
        }

        public void setStrict(boolean strict) {
            this.strict = strict;
        }
    }
}
