package org.dw.cache.store.redisson;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.cache.api.port.CacheLease;
import org.dw.cache.api.port.CacheLeaseService;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

/**
 * 基于持有者令牌的 Redis 租约服务。
 */
public final class RedissonCacheLeaseService implements CacheLeaseService {

    static final String RELEASE_SCRIPT = "if redis.call('get', KEYS[1]) == ARGV[1] then "
            + "return redis.call('del', KEYS[1]) else return 0 end";
    static final String RENEW_SCRIPT = "if redis.call('get', KEYS[1]) == ARGV[1] then "
            + "return redis.call('pexpire', KEYS[1], ARGV[2]) else return 0 end";

    private final RedissonClient client;

    public RedissonCacheLeaseService(RedissonClient client) {
        this.client = client;
    }

    @Override
    public Optional<CacheLease> tryAcquire(String resourceKey, Duration leaseTime) {
        String ownerToken = UUID.randomUUID().toString();
        RBucket<String> bucket = client.getBucket(resourceKey, StringCodec.INSTANCE);
        if (!bucket.setIfAbsent(ownerToken, leaseTime)) {
            return Optional.empty();
        }
        return Optional.of(new RedisLease(resourceKey, ownerToken));
    }

    private final class RedisLease implements CacheLease {

        private final String resourceKey;

        private final String ownerToken;

        private final AtomicBoolean closed = new AtomicBoolean();

        private RedisLease(String resourceKey, String ownerToken) {
            this.resourceKey = resourceKey;
            this.ownerToken = ownerToken;
        }

        @Override
        public String resourceKey() {
            return resourceKey;
        }

        @Override
        public String ownerToken() {
            return ownerToken;
        }

        @Override
        public boolean renew(Duration leaseTime) {
            Number result = client.getScript(StringCodec.INSTANCE)
                .eval(RScript.Mode.READ_WRITE, RENEW_SCRIPT, RScript.ReturnType.INTEGER, List.of(resourceKey),
                        ownerToken, leaseTime.toMillis());
            return result.longValue() == 1L;
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true))
                return;
            client.getScript(StringCodec.INSTANCE)
                .eval(RScript.Mode.READ_WRITE, RELEASE_SCRIPT, RScript.ReturnType.INTEGER, List.of(resourceKey),
                        ownerToken);
        }

    }

}
