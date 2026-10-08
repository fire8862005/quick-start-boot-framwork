package org.dw.idempotent;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.Assert;

@ConfigurationProperties("quick.start.boot.idempotent")
public record IdempotentProperties(@DefaultValue("false") boolean enabled,
        @DefaultValue("quick:idempotent:") String keyPrefix, @DefaultValue("true") boolean annotationEnabled,
        @DefaultValue("30s") Duration processingTimeout, @DefaultValue("24h") Duration retention,
        @DefaultValue("-100") int order) {

    public IdempotentProperties {
        Assert.hasText(keyPrefix, "keyPrefix must not be blank");
        new IdempotentRequest("validation", "validation", processingTimeout, retention);
    }

}
