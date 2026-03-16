package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

class RedissonCacheLockServiceTest {

    @Test
    void shouldReturnLockTokenWhenLockAcquired() throws Exception {
        RedissonClient redissonClient = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock("quick-cache:lock:user::1")).thenReturn(lock);
        when(lock.tryLock(100L, 500L, java.util.concurrent.TimeUnit.MILLISECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        RedissonCacheLockService lockService = new RedissonCacheLockService(redissonClient);
        var token = lockService.tryLock("user::1", Duration.ofMillis(100), Duration.ofMillis(500));

        assertThat(token).isPresent();
        token.orElseThrow().close();
        verify(lock).unlock();
    }
}
