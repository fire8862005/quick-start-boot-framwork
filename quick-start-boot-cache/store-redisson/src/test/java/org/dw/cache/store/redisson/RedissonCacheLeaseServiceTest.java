package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.dw.cache.api.port.CacheLease;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.Codec;

class RedissonCacheLeaseServiceTest {

    @SuppressWarnings("unchecked")
    @Test
    void shouldReleaseByOwnerTokenWithoutThreadOwnership() throws Exception {
        RedissonClient client = mock(RedissonClient.class);
        RBucket<String> bucket = mock(RBucket.class);
        RScript script = mock(RScript.class);
        when(client.<String>getBucket(eq("quick-cache:lease:user:1"), any(Codec.class))).thenReturn(bucket);
        when(client.getScript(any(Codec.class))).thenReturn(script);
        when(bucket.setIfAbsent(any(), eq(Duration.ofSeconds(10)))).thenReturn(true);
        when(script.eval(eq(RScript.Mode.READ_WRITE), any(), eq(RScript.ReturnType.INTEGER),
                eq(List.of("quick-cache:lease:user:1")), any()))
            .thenReturn(1L);

        CacheLease lease = new RedissonCacheLeaseService(client)
            .tryAcquire("quick-cache:lease:user:1", Duration.ofSeconds(10))
            .orElseThrow();
        Thread releaseThread = new Thread(lease::close);
        releaseThread.start();
        releaseThread.join();

        assertThat(lease.ownerToken()).isNotBlank();
        verify(script).eval(eq(RScript.Mode.READ_WRITE), any(), eq(RScript.ReturnType.INTEGER),
                eq(List.of("quick-cache:lease:user:1")), eq(lease.ownerToken()));
    }

}
