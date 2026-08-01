package org.dw.cache.reactive;

import java.time.Duration;

import reactor.core.publisher.Mono;

/** 响应式缓存租约。 */
public interface ReactiveCacheLease {

    String resourceKey();

    String ownerToken();

    Mono<Boolean> renew(Duration leaseTime);

    Mono<Void> release();

}
