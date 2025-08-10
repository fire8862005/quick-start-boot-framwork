package org.dw.cache.core.impl;

import org.dw.cache.manager.TwoLevelCacheManager;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;

/**
 * 订阅 L1 失效消息，并在本地剔除 Caffeine。
 */
public class L1InvalidationSubscriber {

    public L1InvalidationSubscriber(RedissonClient redissonClient, String topicName, TwoLevelCacheManager manager) {
        if (redissonClient == null || topicName == null || topicName.isEmpty()) return;
        RTopic topic = redissonClient.getTopic(topicName);
        topic.addListener(String.class, (channel, key) -> manager.level1().evict(key));
    }
}

