package org.dw.cache.reactive;

import java.time.Duration;

import reactor.core.publisher.Mono;

/** 响应式缓存租约服务，空结果表示未获得租约。 */
public interface ReactiveCacheLeaseService {

    Mono<ReactiveCacheLease> tryAcquire(String resourceKey, Duration leaseTime);

}
