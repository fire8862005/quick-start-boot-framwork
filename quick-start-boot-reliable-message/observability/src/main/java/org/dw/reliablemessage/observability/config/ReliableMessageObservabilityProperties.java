package org.dw.reliablemessage.observability.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * reliable-message 领域可观测性配置。
 */
@ConfigurationProperties(prefix = "quick.reliable-message.observability")
public class ReliableMessageObservabilityProperties {

    /**
     * reliable-message 领域观测开关。
     */
    private boolean enabled = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

}
