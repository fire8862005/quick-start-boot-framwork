package org.dw.cache.store.redisson;

import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheInvalidationListener;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;

/**
 * 基于 Redisson 的缓存失效总线。
 */
public class RedissonCacheInvalidationBus implements CacheInvalidationBus {

    private final RTopic topic;

    public RedissonCacheInvalidationBus(RedissonClient redissonClient, String topicName) {
        this.topic = redissonClient.getTopic(topicName);
    }

    @Override
    public void publish(CacheInvalidationEvent event) {
        topic.publish(event);
    }

    @Override
    public void addListener(CacheInvalidationListener listener) {
        topic.addListener(CacheInvalidationEvent.class, (channel, event) -> listener.onInvalidate(event));
    }

}
