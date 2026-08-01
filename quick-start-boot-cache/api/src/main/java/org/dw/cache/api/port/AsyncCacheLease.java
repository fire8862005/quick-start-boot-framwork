package org.dw.cache.api.port;

import java.time.Duration;
import java.util.concurrent.CompletionStage;

/**
 * 异步缓存租约。
 */
public interface AsyncCacheLease {

    String resourceKey();

    String ownerToken();

    CompletionStage<Boolean> renew(Duration leaseTime);

    CompletionStage<Void> release();

}
