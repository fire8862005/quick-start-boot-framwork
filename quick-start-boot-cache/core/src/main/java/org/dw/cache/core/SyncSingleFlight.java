package org.dw.cache.core;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.LongAdder;

/**
 * 同步单机并发合并器。
 */
public final class SyncSingleFlight {

    private final ConcurrentHashMap<String, CompletableFuture<Object>> inflight = new ConcurrentHashMap<>();

    private final int maximumInflight;

    private final Duration timeout;

    private final LongAdder reused = new LongAdder();

    private final LongAdder timedOut = new LongAdder();

    private final LongAdder rejected = new LongAdder();

    public SyncSingleFlight(int maximumInflight, Duration timeout) {
        if (maximumInflight <= 0) {
            throw new IllegalArgumentException("并发合并容量必须大于零");
        }
        this.maximumInflight = maximumInflight;
        this.timeout = Objects.requireNonNull(timeout, "并发合并超时时间不能为空");
    }

    @SuppressWarnings("unchecked")
    public <T> T execute(String key, Callable<T> loader) throws Exception {
        CompletableFuture<Object> existing = inflight.get(key);
        if (existing != null) {
            reused.increment();
            return (T) await(existing, key);
        }
        if (inflight.size() >= maximumInflight) {
            rejected.increment();
            throw new IllegalStateException("并发合并容量已满");
        }
        CompletableFuture<Object> promise = new CompletableFuture<>();
        existing = inflight.putIfAbsent(key, promise);
        if (existing != null) {
            reused.increment();
            return (T) await(existing, key);
        }
        try {
            T value = loader.call();
            promise.complete(value);
            return value;
        }
        catch (Throwable failure) {
            promise.completeExceptionally(failure);
            if (failure instanceof Exception exception) {
                throw exception;
            }
            throw new RuntimeException(failure);
        }
        finally {
            inflight.remove(key, promise);
        }
    }

    private Object await(CompletableFuture<Object> promise, String key) throws Exception {
        try {
            return promise.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }
        catch (TimeoutException exception) {
            timedOut.increment();
            throw new IllegalStateException("等待并发合并结果超时: " + key, exception);
        }
        catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof Exception checked) {
                throw checked;
            }
            throw new RuntimeException(cause);
        }
    }

    public int inflightCount() {
        return inflight.size();
    }

    public long reusedCount() {
        return reused.sum();
    }

    public long timeoutCount() {
        return timedOut.sum();
    }

    public long rejectedCount() {
        return rejected.sum();
    }

}
