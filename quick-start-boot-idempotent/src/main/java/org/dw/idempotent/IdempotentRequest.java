package org.dw.idempotent;

import java.time.Duration;
import org.springframework.util.Assert;

public record IdempotentRequest(String resource, String key, Duration processingTimeout, Duration retention) {

    public IdempotentRequest {
        Assert.hasText(resource, "resource must not be blank");
        Assert.hasText(key, "key must not be blank");
        Assert.notNull(processingTimeout, "processingTimeout must not be null");
        Assert.notNull(retention, "retention must not be null");
        Assert.isTrue(processingTimeout.toMillis() > 0, "processingTimeout must be at least 1ms");
        Assert.isTrue(retention.toMillis() > 0, "retention must be at least 1ms");
    }

}
