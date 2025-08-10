package org.dw.cache.config.rules;

import java.time.Duration;

import org.dw.cache.config.CacheWriteProperties;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class CacheRule {
    private String namespace;
    private String entity;

    private Double ttlJitterPercent;
    private Duration nullTtl;
    private Boolean breakdownLockEnabled;
    private Duration lockWaitTime;
    private Duration lockLeaseTime;
    private String invalidationTopic;

    private Duration defaultTtl;
    private Duration logicalTtl;
    private Duration refreshCooldown;

    private Boolean l2Enabled;
    private CacheWriteProperties.Strategy writeStrategy;

}

