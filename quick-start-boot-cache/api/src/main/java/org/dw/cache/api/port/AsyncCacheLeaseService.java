package org.dw.cache.api.port;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletionStage;

/**
 * 异步缓存租约服务。
 */
public interface AsyncCacheLeaseService {

    CompletionStage<Optional<AsyncCacheLease>> tryAcquire(String resourceKey, Duration leaseTime);

}
