package org.dw.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.Assert;

@ConfigurationProperties("quick.start.boot.ratelimit")
public record RateLimitProperties(@DefaultValue("false") boolean enabled,
        @DefaultValue("quick:ratelimit:") String keyPrefix, @DefaultValue("true") boolean annotationEnabled,
        @DefaultValue("100") long limit, @DefaultValue("1s") java.time.Duration window,
        @DefaultValue("-200") int order) {

    public RateLimitProperties {
        Assert.hasText(keyPrefix, "keyPrefix must not be blank");
        new RateLimitRequest("validation", "", limit, window);
    }

}
