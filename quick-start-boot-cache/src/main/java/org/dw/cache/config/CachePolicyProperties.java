package org.dw.cache.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
@ConfigurationProperties(prefix = "quick.cache.policy")
public class CachePolicyProperties {

    /**
     * TTL 抖动百分比，范围 [0, 0.5]，例如 0.15 表示 ±15% 随机抖动。
     */
    private double ttlJitterPercent = 0.15;

    /**
     * 空值占位的短 TTL。
     */
    private Duration nullTtl = Duration.ofSeconds(30);

    /**
     * 是否启用互斥锁，防止热点 Key 击穿。
     */
    private boolean breakdownLockEnabled = true;

    /**
     * 互斥锁等待时间。
     */
    private Duration lockWaitTime = Duration.ofSeconds(1);

    /**
     * 互斥锁租约时间。
     */
    private Duration lockLeaseTime = Duration.ofSeconds(5);

    /**
     * L1 失效同步使用的 Topic 名。
     */
    private String invalidationTopic = "quick:cache:evict";

    /**
     * 预估布隆容量与误判率
     */
    private long bloomExpectedInsertions = 1_000_000L;
    private double bloomFalsePositiveProbability = 0.01;

}

