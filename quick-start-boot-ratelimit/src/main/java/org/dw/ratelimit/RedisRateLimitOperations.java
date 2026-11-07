package org.dw.ratelimit;

import java.time.Duration;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import quick.start.boot.core.aop.MethodKeySupport;

/** 单键 Lua 保证 Redis Cluster 下的原子固定窗口。拒绝不延长窗口。 */
final class RedisRateLimitOperations implements RateLimitOperations {

    private static final DefaultRedisScript<List> ACQUIRE = new DefaultRedisScript<>("""
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
                count = 0
                redis.call('SET', KEYS[1], 0, 'PX', ARGV[2])
                ttl = tonumber(ARGV[2])
            end
            if count >= tonumber(ARGV[1]) then return {0, 0, ttl} end
            count = redis.call('INCR', KEYS[1])
            return {1, tonumber(ARGV[1]) - count, ttl}
            """, List.class);

    private final StringRedisTemplate redis;

    private final String prefix;

    RedisRateLimitOperations(StringRedisTemplate redis, String prefix) {
        this.redis = redis;
        this.prefix = prefix;
    }

    @Override
    public RateLimitResult acquire(RateLimitRequest request) {
        List<?> result = redis.execute(ACQUIRE,
                List.of(prefix + MethodKeySupport.digest(request.resource(), request.key())),
                Long.toString(request.limit()), Long.toString(request.window().toMillis()));
        if (result == null || result.size() != 3) {
            throw new IllegalStateException("Invalid Redis rate limit result");
        }
        return new RateLimitResult(((Number) result.get(0)).longValue() == 1, ((Number) result.get(1)).longValue(),
                Duration.ofMillis(((Number) result.get(2)).longValue()));
    }

}
