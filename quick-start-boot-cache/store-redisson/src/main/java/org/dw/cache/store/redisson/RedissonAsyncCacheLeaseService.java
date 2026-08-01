package org.dw.cache.store.redisson;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.cache.api.port.AsyncCacheLease;
import org.dw.cache.api.port.AsyncCacheLeaseService;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

/** 异步 Redis 令牌租约服务。 */
public final class RedissonAsyncCacheLeaseService implements AsyncCacheLeaseService {

    private final RedissonClient client;

    public RedissonAsyncCacheLeaseService(RedissonClient client) {
        this.client = client;
    }

    @Override
    public CompletionStage<Optional<AsyncCacheLease>> tryAcquire(String key, Duration ttl) {
        String token = UUID.randomUUID().toString();
        RBucket<String> bucket = client.getBucket(key, StringCodec.INSTANCE);
        return bucket.setIfAbsentAsync(token, ttl)
            .thenApply(acquired -> acquired ? Optional.of(new Lease(key, token)) : Optional.empty());
    }

    private final class Lease implements AsyncCacheLease {

        private final String key;

        private final String token;

        private final AtomicBoolean released = new AtomicBoolean();

        private Lease(String key, String token) {
            this.key = key;
            this.token = token;
        }

        @Override
        public String resourceKey() {
            return key;
        }

        @Override
        public String ownerToken() {
            return token;
        }

        @Override
        public CompletionStage<Boolean> renew(Duration ttl) {
            return client.getScript(StringCodec.INSTANCE)
                .<Number>evalAsync(RScript.Mode.READ_WRITE, RedissonCacheLeaseService.RENEW_SCRIPT,
                        RScript.ReturnType.INTEGER, List.of(key), token, ttl.toMillis())
                .thenApply(value -> value.longValue() == 1L);
        }

        @Override
        public CompletionStage<Void> release() {
            if (!released.compareAndSet(false, true))
                return CompletableFuture.completedFuture(null);
            return client.getScript(StringCodec.INSTANCE)
                .<Number>evalAsync(RScript.Mode.READ_WRITE, RedissonCacheLeaseService.RELEASE_SCRIPT,
                        RScript.ReturnType.INTEGER, List.of(key), token)
                .thenApply(ignored -> null);
        }

    }

}
