package org.dw.cache.store.redisson;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.cache.reactive.ReactiveCacheLease;
import org.dw.cache.reactive.ReactiveCacheLeaseService;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import reactor.core.publisher.Mono;

/**
 * 响应式 Redis 令牌租约服务。
 */
public final class RedissonReactiveCacheLeaseService implements ReactiveCacheLeaseService {

    private final RedissonClient client;

    public RedissonReactiveCacheLeaseService(RedissonClient client) {
        this.client = client;
    }

    @Override
    public Mono<ReactiveCacheLease> tryAcquire(String key, Duration ttl) {
        return Mono.defer(() -> {
            String token = UUID.randomUUID().toString();
            return client.reactive()
                .<String>getBucket(key, StringCodec.INSTANCE)
                .setIfAbsent(token, ttl)
                .flatMap(acquired -> acquired ? Mono.just(new Lease(key, token)) : Mono.empty());
        });
    }

    private final class Lease implements ReactiveCacheLease {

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
        public Mono<Boolean> renew(Duration ttl) {
            return client.reactive()
                .getScript(StringCodec.INSTANCE)
                .<Number>eval(RScript.Mode.READ_WRITE, RedissonCacheLeaseService.RENEW_SCRIPT,
                        RScript.ReturnType.INTEGER, List.of(key), token, ttl.toMillis())
                .map(value -> value.longValue() == 1L);
        }

        @Override
        public Mono<Void> release() {
            return Mono.defer(() -> {
                if (!released.compareAndSet(false, true)) {
                    return Mono.empty();
                }
                return client.reactive()
                    .getScript(StringCodec.INSTANCE)
                    .<Number>eval(RScript.Mode.READ_WRITE, RedissonCacheLeaseService.RELEASE_SCRIPT,
                            RScript.ReturnType.INTEGER, List.of(key), token)
                    .then();
            });
        }

    }

}
