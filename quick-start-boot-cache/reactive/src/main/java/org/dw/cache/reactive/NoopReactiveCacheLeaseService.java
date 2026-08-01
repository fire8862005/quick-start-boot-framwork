package org.dw.cache.reactive;

import java.time.Duration;

import reactor.core.publisher.Mono;

final class NoopReactiveCacheLeaseService implements ReactiveCacheLeaseService {

    @Override
    public Mono<ReactiveCacheLease> tryAcquire(String key, Duration ttl) {
        return Mono.just(new ReactiveCacheLease() {
            @Override
            public String resourceKey() {
                return key;
            }

            @Override
            public String ownerToken() {
                return "none";
            }

            @Override
            public Mono<Boolean> renew(Duration leaseTime) {
                return Mono.just(true);
            }

            @Override
            public Mono<Void> release() {
                return Mono.empty();
            }
        });
    }

}
