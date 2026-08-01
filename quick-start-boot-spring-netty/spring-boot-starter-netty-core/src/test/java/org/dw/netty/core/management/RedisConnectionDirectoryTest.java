package org.dw.netty.core.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import org.dw.netty.common.support.NettyProperties.ConnectionProperties.RedisProperties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisConnectionDirectoryTest {

    @Test
    void shouldRegisterConnectionAndRefreshNodeHeartbeat() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        RedisProperties properties = redisProperties();

        RedisConnectionDirectory directory = new RedisConnectionDirectory(redisTemplate, "node-a", properties);

        assertThat(directory.registerConnection("c1", "node-a", "127.0.0.1")).isTrue();

        verify(hashOperations).putAll(eq("test:connection:c1"), any(Map.class));
        verify(redisTemplate).expire("test:connection:c1", Duration.ofMinutes(30));
        verify(hashOperations).put(eq("test:node:node-a"), eq("timestamp"), anyString());
        verify(redisTemplate).expire("test:node:node-a", Duration.ofMinutes(20));
    }

    @Test
    void shouldListConnectionsByScanWithoutKeys() {
        StringRedisTemplate redisTemplate = redisTemplateWithScanResult("test:connection:c1");
        RedisConnectionDirectory directory = new RedisConnectionDirectory(redisTemplate, "node-a", redisProperties());

        assertThat(directory.getAllConnectionIds()).containsExactly("c1");

        verify(redisTemplate, never()).keys(anyString());
    }

    @Test
    void shouldListNodesByScanWithoutKeys() {
        StringRedisTemplate redisTemplate = redisTemplateWithScanResult("test:node:node-a");
        RedisConnectionDirectory directory = new RedisConnectionDirectory(redisTemplate, "node-a", redisProperties());

        assertThat(directory.getAllNodeIds()).containsExactly("node-a");

        verify(redisTemplate, never()).keys(anyString());
    }

    private RedisProperties redisProperties() {
        RedisProperties properties = new RedisProperties();
        properties.setKeyPrefix("test");
        properties.setConnectionTtl(Duration.ofMinutes(30));
        properties.setNodeTtl(Duration.ofMinutes(20));
        properties.setScanCount(5);
        return properties;
    }

    private StringRedisTemplate redisTemplateWithScanResult(String key) {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        RedisConnection redisConnection = mock(RedisConnection.class);
        @SuppressWarnings("unchecked")
        Cursor<byte[]> cursor = mock(Cursor.class);
        when(cursor.hasNext()).thenReturn(true, false);
        when(cursor.next()).thenReturn(key.getBytes(StandardCharsets.UTF_8));
        when(redisConnection.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(redisTemplate.execute(any(RedisCallback.class))).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            RedisCallback<Object> callback = invocation.getArgument(0);
            return callback.doInRedis(redisConnection);
        });
        return redisTemplate;
    }

}
