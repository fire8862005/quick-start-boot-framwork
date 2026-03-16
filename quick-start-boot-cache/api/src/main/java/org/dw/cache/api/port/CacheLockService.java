package org.dw.cache.api.port;

import java.time.Duration;
import java.util.Optional;

/**
 * 分布式锁端口。
 */
public interface CacheLockService {

    Optional<CacheLockToken> tryLock(String key, Duration waitTime, Duration leaseTime);
}
