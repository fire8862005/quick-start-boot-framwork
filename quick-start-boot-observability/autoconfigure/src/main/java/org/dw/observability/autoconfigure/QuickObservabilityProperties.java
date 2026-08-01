package org.dw.observability.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 平台级公共可观测性配置。
 */
@ConfigurationProperties(prefix = "quick.observability")
public class QuickObservabilityProperties {

    /**
     * 平台级可观测性总开关。
     */
    private boolean enabled = true;

    /**
     * 是否开启日志关联能力。
     */
    private boolean logCorrelationEnabled = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isLogCorrelationEnabled() {
        return logCorrelationEnabled;
    }

    public void setLogCorrelationEnabled(boolean logCorrelationEnabled) {
        this.logCorrelationEnabled = logCorrelationEnabled;
    }

}
