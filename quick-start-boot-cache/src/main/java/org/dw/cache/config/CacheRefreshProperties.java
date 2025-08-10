package org.dw.cache.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "quick.cache.refresh")
public class CacheRefreshProperties {
    private boolean enabled = true;
    private Duration defaultLogicalTtl = Duration.ZERO; // 0 表示不启用逻辑过期
    private Duration cooldown = Duration.ofSeconds(30); // 刷新冷却时间，避免频繁刷新
    private int executorThreads = 2;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Duration getDefaultLogicalTtl() {
        return defaultLogicalTtl;
    }

    public void setDefaultLogicalTtl(Duration defaultLogicalTtl) {
        this.defaultLogicalTtl = defaultLogicalTtl;
    }

    public Duration getCooldown() {
        return cooldown;
    }

    public void setCooldown(Duration cooldown) {
        this.cooldown = cooldown;
    }

    public int getExecutorThreads() {
        return executorThreads;
    }

    public void setExecutorThreads(int executorThreads) {
        this.executorThreads = executorThreads;
    }
}

