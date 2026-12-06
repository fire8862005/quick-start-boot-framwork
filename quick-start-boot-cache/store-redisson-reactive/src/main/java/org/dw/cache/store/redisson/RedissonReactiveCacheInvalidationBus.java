package org.dw.cache.store.redisson;

import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.reactive.ReactiveCacheInvalidationBus;
import org.redisson.api.RedissonClient;

import reactor.core.publisher.Mono;

/**
 * 基于 Redisson Reactive API 的非阻塞缓存失效广播发布器。
 */
public final class RedissonReactiveCacheInvalidationBus implements ReactiveCacheInvalidationBus {

    private final RedissonClient client;

    private final String topicName;

    public RedissonReactiveCacheInvalidationBus(RedissonClient client, String topicName) {
        this.client = client;
        this.topicName = topicName;
    }

    @Override
    public Mono<Void> publish(CacheInvalidationEvent event) {
        return Mono.defer(() -> client.reactive().getTopic(topicName).publish(event).then());
    }

}
