package org.dw.reliablemessage.lock.redisson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.redisson.api.RExpirable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

/**
 * Redisson 分布式锁测试。
 */
class RedissonDistributedExecutionLockTest {

    @Test
    void shouldRenewLeaseByDirectTtlExtension() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        RLock lock = mock(RLock.class, withSettings().extraInterfaces(RExpirable.class));
        RExpirable expirable = (RExpirable) lock;
        when(redissonClient.getLock("lock-a")).thenReturn(lock);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(expirable.expire(Duration.ofMillis(5000L))).thenReturn(true);
        RedissonDistributedExecutionLock executionLock = new RedissonDistributedExecutionLock(redissonClient);

        boolean renewed = executionLock.renewLock("lock-a", 5000L);

        assertThat(renewed).isTrue();
        verify(expirable).expire(Duration.ofMillis(5000L));
    }

    @Test
    void shouldReturnFalseWhenCurrentThreadAlreadyLostOwnership() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock("lock-b")).thenReturn(lock);
        when(lock.isHeldByCurrentThread()).thenReturn(false);
        RedissonDistributedExecutionLock executionLock = new RedissonDistributedExecutionLock(redissonClient);

        boolean renewed = executionLock.renewLock("lock-b", 5000L);

        assertThat(renewed).isFalse();
    }

}
