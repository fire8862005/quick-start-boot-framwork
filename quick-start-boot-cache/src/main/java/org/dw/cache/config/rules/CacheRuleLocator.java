package org.dw.cache.config.rules;

import java.time.Duration;
import java.util.Objects;

import org.dw.cache.config.CacheLevel2Properties;
import org.dw.cache.config.CachePolicyProperties;
import org.dw.cache.config.CacheRefreshProperties;
import org.dw.cache.config.CacheWriteProperties;

public class CacheRuleLocator {
    private final CacheRuleProperties rules;
    private final CachePolicyProperties policy;
    private final CacheRefreshProperties refresh;
    private final CacheLevel2Properties l2;
    private final CacheWriteProperties write;

    public CacheRuleLocator(CacheRuleProperties rules,
                            CachePolicyProperties policy,
                            CacheRefreshProperties refresh,
                            CacheLevel2Properties l2,
                            CacheWriteProperties write) {
        this.rules = rules;
        this.policy = policy;
        this.refresh = refresh;
        this.l2 = l2;
        this.write = write;
    }

    public EffectiveRule resolve(String namespace, String entity) {
        CacheRule match = rules.getItems().stream()
                .filter(r -> Objects.equals(r.getNamespace(), namespace) && Objects.equals(r.getEntity(), entity))
                .findFirst().orElse(null);
        return new EffectiveRule(match, policy, refresh, l2, write);
    }

    public static class EffectiveRule {
        public final double ttlJitterPercent;
        public final Duration nullTtl;
        public final boolean breakdownLockEnabled;
        public final Duration lockWaitTime;
        public final Duration lockLeaseTime;
        public final String invalidationTopic;
        public final Duration defaultTtl;
        public final Duration logicalTtl;
        public final Duration refreshCooldown;
        public final boolean l2Enabled;
        public final CacheWriteProperties.Strategy writeStrategy;

        public EffectiveRule(CacheRule r, CachePolicyProperties p, CacheRefreshProperties rf, CacheLevel2Properties l2, CacheWriteProperties w) {
            this.ttlJitterPercent = r != null && r.getTtlJitterPercent() != null ? r.getTtlJitterPercent() : p.getTtlJitterPercent();
            this.nullTtl = r != null && r.getNullTtl() != null ? r.getNullTtl() : p.getNullTtl();
            this.breakdownLockEnabled = r != null && r.getBreakdownLockEnabled() != null ? r.getBreakdownLockEnabled() : p.isBreakdownLockEnabled();
            this.lockWaitTime = r != null && r.getLockWaitTime() != null ? r.getLockWaitTime() : p.getLockWaitTime();
            this.lockLeaseTime = r != null && r.getLockLeaseTime() != null ? r.getLockLeaseTime() : p.getLockLeaseTime();
            this.invalidationTopic = r != null && r.getInvalidationTopic() != null ? r.getInvalidationTopic() : p.getInvalidationTopic();
            this.defaultTtl = r != null && r.getDefaultTtl() != null ? r.getDefaultTtl() : l2.getDefaultTtl();
            this.logicalTtl = r != null && r.getLogicalTtl() != null ? r.getLogicalTtl() : rf.getDefaultLogicalTtl();
            this.refreshCooldown = r != null && r.getRefreshCooldown() != null ? r.getRefreshCooldown() : rf.getCooldown();
            this.l2Enabled = r != null && r.getL2Enabled() != null ? r.getL2Enabled() : l2.isEnabled();
            this.writeStrategy = r != null && r.getWriteStrategy() != null ? r.getWriteStrategy() : w.getStrategy();
        }
    }
}

