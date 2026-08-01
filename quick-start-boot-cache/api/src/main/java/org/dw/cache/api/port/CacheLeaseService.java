package org.dw.cache.api.port;

import java.time.Duration;
import java.util.Optional;

/**
 * 同步缓存租约服务。
 */
public interface CacheLeaseService {

    Optional<CacheLease> tryAcquire(String resourceKey, Duration leaseTime);

}
