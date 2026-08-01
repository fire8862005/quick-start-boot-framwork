package org.dw.cache.autoconfigure.config;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * QuickCache 配置模型。
 * <p>
 * 这份配置同时驱动注解链路、编程式网关、后台刷新线程池、本地/远程 store 选择和 Resilience4j guard，
 * 因而可以把它理解成整个缓存模块的“运行时策略入口”。
 */
@ConfigurationProperties(prefix = "quick.cache")
public class QuickCacheProperties {

    /**
     * 模块总开关。
     */
    private boolean enabled = true;

    /**
     * 当前实例唯一标识，主要用于失效广播去重和多实例区分。
     */
    private String instanceId = UUID.randomUUID().toString();

    /**
     * 后台刷新线程池大小。
     */
    private int refreshExecutorThreads = 2;

    /**
     * 命名策略集合，缺省始终至少有一个 `default`。
     */
    private Map<String, PolicyProperties> policies = defaultPolicies();

    /**
     * provider 选择与底层实现细节。
     */
    private ProvidersProperties providers = new ProvidersProperties();

    /**
     * Resilience4j guard 相关配置。
     */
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

        /**
         * 普通值物理 TTL。
         */
        private Duration timeToLive = Duration.ofMinutes(10);

        /**
         * 空值缓存 TTL。
         */
        private Duration nullValueTimeToLive = Duration.ofSeconds(30);

        /**
         * 逻辑过期时间；为 0 表示关闭后台刷新模式。
         */
        private Duration logicalExpireAfter = Duration.ZERO;

        /**
         * 同一 key 两次刷新之间的最小间隔。
         */
        private Duration refreshCooldown = Duration.ofSeconds(30);

        /**
         * 单次业务回源允许的最长时间。
         */
        private Duration loadTimeout = Duration.ofSeconds(30);

        /**
         * 本机并发回源合并允许的最长时间。
         */
        private Duration singleFlightTimeout = Duration.ofSeconds(30);

        /** 租约有效时间。 */
        private Duration leaseTime = Duration.ofSeconds(10);

        /** 租约自动续期间隔。 */
        private Duration leaseRenewInterval = Duration.ofSeconds(3);

        /** 获取租约和等待缓存填充的总时间。 */
        private Duration leaseAcquireTimeout = Duration.ofSeconds(5);

        /** 单进程最多允许的运行中回源任务数。 */
        private int maximumInflight = 10_000;

        /**
         * 是否允许缓存 null。
         */
        private boolean cacheNullValues = true;

        /**
         * 是否启用本地缓存层。
         */
        private boolean localEnabled = true;

        /**
         * 是否启用远程缓存层。
         */
        private boolean remoteEnabled;

        /** 是否在写后广播本地缓存失效。 */
        private boolean invalidationEnabled;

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

        public Duration getLoadTimeout() {
            return loadTimeout;
        }

        public void setLoadTimeout(Duration value) {
            loadTimeout = value;
        }

        public Duration getSingleFlightTimeout() {
            return singleFlightTimeout;
        }

        public void setSingleFlightTimeout(Duration value) {
            singleFlightTimeout = value;
        }

        public Duration getLeaseTime() {
            return leaseTime;
        }

        public void setLeaseTime(Duration value) {
            leaseTime = value;
        }

        public Duration getLeaseRenewInterval() {
            return leaseRenewInterval;
        }

        public void setLeaseRenewInterval(Duration value) {
            leaseRenewInterval = value;
        }

        public Duration getLeaseAcquireTimeout() {
            return leaseAcquireTimeout;
        }

        public void setLeaseAcquireTimeout(Duration value) {
            leaseAcquireTimeout = value;
        }

        public int getMaximumInflight() {
            return maximumInflight;
        }

        public void setMaximumInflight(int value) {
            maximumInflight = value;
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

        public boolean isInvalidationEnabled() {
            return invalidationEnabled;
        }

        public void setInvalidationEnabled(boolean invalidationEnabled) {
            this.invalidationEnabled = invalidationEnabled;
        }

    }

    public static class ProvidersProperties {

        /**
         * 本地 provider 选择。
         */
        private ProviderRefProperties local = new ProviderRefProperties("caffeine");

        /**
         * 远程 provider 选择。
         */
        private ProviderRefProperties remote = new ProviderRefProperties("redisson");

        /**
         * Caffeine 细节配置。
         */
        private CaffeineProperties caffeine = new CaffeineProperties();

        /**
         * Redisson 细节配置。
         */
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

        /**
         * 最大缓存条目数。
         */
        private long maximumSize = 20_000L;

        /**
         * Caffeine 兜底过期时间。
         */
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

        /**
         * 远程失效广播主题。
         */
        private String invalidationTopic = "quick-cache:invalidate";

        public String getInvalidationTopic() {
            return invalidationTopic;
        }

        public void setInvalidationTopic(String invalidationTopic) {
            this.invalidationTopic = invalidationTopic;
        }

    }

    public static class ResilienceProperties {

        /**
         * 是否启用 Resilience4j guard 自动装配。
         */
        private boolean enabled = true;

        /**
         * guard 自身异常是否 fail-fast。
         */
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
