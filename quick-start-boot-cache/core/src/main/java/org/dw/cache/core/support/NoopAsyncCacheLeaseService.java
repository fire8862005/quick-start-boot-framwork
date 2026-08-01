package org.dw.cache.core.support;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.port.AsyncCacheLease;
import org.dw.cache.api.port.AsyncCacheLeaseService;

/**
 * 异步租约空实现。
 */
public final class NoopAsyncCacheLeaseService implements AsyncCacheLeaseService {

    private static final AsyncCacheLease LEASE = new AsyncCacheLease() {
        @Override
        public String resourceKey() {
            return "none";
        }

        @Override
        public String ownerToken() {
            return "none";
        }

        @Override
        public CompletionStage<Boolean> renew(Duration leaseTime) {
            return CompletableFuture.completedFuture(true);
        }

        @Override
        public CompletionStage<Void> release() {
            return CompletableFuture.completedFuture(null);
        }
    };

    @Override
    public CompletionStage<Optional<AsyncCacheLease>> tryAcquire(String key, Duration ttl) {
        return CompletableFuture.completedFuture(Optional.of(LEASE));
    }

}
