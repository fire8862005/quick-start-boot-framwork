package org.dw.cache.core.support;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.api.port.CacheLease;
import org.dw.cache.api.port.CacheLeaseService;

/**
 * 未启用远程租约时的空实现。
 */
public final class NoopCacheLeaseService implements CacheLeaseService {

    private static final CacheLease NOOP_LEASE = new CacheLease() {
        @Override
        public String resourceKey() {
            return "none";
        }

        @Override
        public String ownerToken() {
            return "none";
        }

        @Override
        public boolean renew(Duration leaseTime) {
            return true;
        }

        @Override
        public void close() {
        }
    };

    @Override
    public Optional<CacheLease> tryAcquire(String resourceKey, Duration leaseTime) {
        return Optional.of(NOOP_LEASE);
    }

}
