package org.dw.idempotent;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import org.reactivestreams.Publisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.util.Assert;

final class RedisIdempotentOperations implements IdempotentOperations {

    private static final DefaultRedisScript<Long> COMPLETE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
            redis.call('SET', KEYS[1], 'completed', 'PX', ARGV[2])
            return 1
            """, Long.class);

    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
            return redis.call('DEL', KEYS[1])
            """, Long.class);

    private final StringRedisTemplate redis;

    private final String prefix;

    RedisIdempotentOperations(StringRedisTemplate redis, String prefix) {
        this.redis = redis;
        this.prefix = prefix;
    }

    @Override
    public <T> T execute(IdempotentRequest request, IdempotentAction<T> action) throws Throwable {
        Assert.notNull(action, "action must not be null");
        String key = prefix + MethodRuleSupport.digest(request.resource(), request.key());
        String owner = UUID.randomUUID().toString();
        Boolean acquired = redis.opsForValue().setIfAbsent(key, owner, request.processingTimeout());
        if (!Boolean.TRUE.equals(acquired)) {
            if (acquired == null) {
                throw new IllegalStateException("Redis did not confirm idempotent acquisition");
            }
            throw new DuplicateExecutionException(request.resource());
        }
        T result;
        try {
            result = action.execute();
        }
        catch (Throwable failure) {
            try {
                redis.execute(RELEASE, List.of(key), owner);
            }
            catch (Throwable releaseFailure) {
                failure.addSuppressed(releaseFailure);
            }
            throw failure;
        }
        // 异步动作可能已经开始执行，误用时保留租约，避免立即允许重复请求。
        Assert.isTrue(!(result instanceof CompletionStage<?> || result instanceof Future<?>
                || result instanceof Publisher<?>), "Idempotent action must complete synchronously");
        // 业务成功后的 Redis 故障保留租约，避免立即重试再次执行副作用。
        Long completed = redis.execute(COMPLETE, List.of(key), owner, Long.toString(request.retention().toMillis()));
        if (!Long.valueOf(1).equals(completed)) {
            throw new IdempotentLeaseLostException(request.resource());
        }
        return result;
    }

}
