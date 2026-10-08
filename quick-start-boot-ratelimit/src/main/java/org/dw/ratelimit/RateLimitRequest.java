package org.dw.ratelimit;

import java.time.Duration;
import org.springframework.util.Assert;

public record RateLimitRequest(String resource, String key, long limit, Duration window) {

    public RateLimitRequest {
        Assert.hasText(resource, "resource must not be blank");
        Assert.notNull(key, "key must not be null");
        Assert.isTrue(limit > 0 && limit <= 1_000_000_000L, "limit must be between 1 and 1000000000");
        Assert.notNull(window, "window must not be null");
        Assert.isTrue(window.toMillis() > 0, "window must be at least 1ms");
    }

}
