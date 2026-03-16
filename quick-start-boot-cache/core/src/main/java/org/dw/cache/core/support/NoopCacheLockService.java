package org.dw.cache.core.support;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.api.port.CacheLockService;
import org.dw.cache.api.port.CacheLockToken;

/**
 * 空实现分布式锁。
 */
public class NoopCacheLockService implements CacheLockService {

    @Override
    public Optional<CacheLockToken> tryLock(String key, Duration waitTime, Duration leaseTime) {
        return Optional.empty();
    }
}
