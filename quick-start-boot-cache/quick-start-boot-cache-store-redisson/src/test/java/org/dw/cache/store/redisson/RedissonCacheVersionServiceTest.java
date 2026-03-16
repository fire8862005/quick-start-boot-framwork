package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;

class RedissonCacheVersionServiceTest {

    @Test
    void shouldReadAndIncrementVersion() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        RAtomicLong atomicLong = mock(RAtomicLong.class);
        when(redissonClient.getAtomicLong("quick-cache:version:user:42")).thenReturn(atomicLong);
        when(atomicLong.get()).thenReturn(3L);
        when(atomicLong.incrementAndGet()).thenReturn(4L);

        RedissonCacheVersionService versionService = new RedissonCacheVersionService(redissonClient);

        assertThat(versionService.currentVersion("user", "42")).isEqualTo("3");
        assertThat(versionService.nextVersion("user", "42")).isEqualTo("4");
    }
}
