package org.dw.cache.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 缓存模块基础配置（Phase 0）。
 * 仅提供启用开关，后续 Phase 补充具体参数。
 */
@ConfigurationProperties(prefix = "quick.cache")
public class CacheModuleProperties {

    /**
     * 是否启用缓存模块自动装配。
     */
    private boolean enabled = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}

