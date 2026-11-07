package org.dw.idempotent;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import org.reactivestreams.Publisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;
import quick.start.boot.core.aop.MethodKeySupport;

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
        Assert.state(
                !TransactionSynchronizationManager.isActualTransactionActive()
                        || TransactionSynchronizationManager.isSynchronizationActive(),
                "Idempotent execution requires transaction synchronization for an active transaction");
        String key = prefix + MethodKeySupport.digest(request.resource(), request.key());
        String owner = UUID.randomUUID().toString();
        acquire(request, key, owner);
        T result;
        try {
            result = action.execute();
        }
        catch (Throwable failure) {
            releaseAfterFailure(request, key, owner, failure);
            throw failure;
        }
        // 异步动作可能已经开始执行，误用时保留租约，避免立即允许重复请求。
        Assert.isTrue(!(result instanceof CompletionStage<?> || result instanceof Future<?>
                || result instanceof Publisher<?>), "Idempotent action must complete synchronously");
        if (!deferToTransaction(request, key, owner)) {
            complete(request, key, owner);
        }
        return result;
    }

    private void acquire(IdempotentRequest request, String key, String owner) {
        Boolean acquired = redis.opsForValue().setIfAbsent(key, owner, request.processingTimeout());
        if (!Boolean.TRUE.equals(acquired)) {
            if (acquired == null) {
                throw new IllegalStateException("Redis did not confirm idempotent acquisition");
            }
            throw new DuplicateExecutionException(request.resource());
        }
    }

    private void releaseAfterFailure(IdempotentRequest request, String key, String owner, Throwable failure) {
        try {
            // 外层可能捕获业务异常后继续提交，不能在事务结束前允许重入。
            if (!deferToTransaction(request, key, owner)) {
                release(key, owner);
            }
        }
        catch (Throwable releaseFailure) {
            failure.addSuppressed(releaseFailure);
        }
    }

    private boolean deferToTransaction(IdempotentRequest request, String key, String owner) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            return false;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                complete(request, key, owner);
            }

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    release(key, owner);
                }
                // 事务结果不明时保留租约，交由超时和业务唯一约束兜底。
            }
        });
        return true;
    }

    private void complete(IdempotentRequest request, String key, String owner) {
        // 业务成功后的 Redis 故障保留租约，避免立即重试再次执行副作用。
        Long completed = redis.execute(COMPLETE, List.of(key), owner, Long.toString(request.retention().toMillis()));
        if (!Long.valueOf(1).equals(completed)) {
            throw new IdempotentLeaseLostException(request.resource());
        }
    }

    private void release(String key, String owner) {
        redis.execute(RELEASE, List.of(key), owner);
    }

}
