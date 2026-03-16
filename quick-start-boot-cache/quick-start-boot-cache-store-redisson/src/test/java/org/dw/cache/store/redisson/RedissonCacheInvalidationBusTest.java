package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicReference;

import org.dw.cache.api.model.CacheInvalidationEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;

class RedissonCacheInvalidationBusTest {

    @Test
    void shouldPublishAndDispatchInvalidationEvent() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        @SuppressWarnings("unchecked")
        RTopic topic = mock(RTopic.class);
        when(redissonClient.getTopic("quick-cache:invalidate")).thenReturn(topic);

        RedissonCacheInvalidationBus bus = new RedissonCacheInvalidationBus(redissonClient, "quick-cache:invalidate");
        CacheInvalidationEvent event = new CacheInvalidationEvent("instance-a", "user", "user::1");
        bus.publish(event);

        verify(topic).publish(event);

        AtomicReference<CacheInvalidationEvent> consumed = new AtomicReference<>();
        bus.addListener(consumed::set);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<org.redisson.api.listener.MessageListener<CacheInvalidationEvent>> captor =
                ArgumentCaptor.forClass(org.redisson.api.listener.MessageListener.class);
        verify(topic).addListener(eq(CacheInvalidationEvent.class), captor.capture());
        captor.getValue().onMessage("quick-cache:invalidate", event);

        assertThat(consumed.get()).isEqualTo(event);
    }
}
