package org.dw.cache.core;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.concurrent.atomic.LongAdder;

/**
 * 异步单机并发合并器。
 */
public final class AsyncSingleFlight {

    private final ConcurrentHashMap<String, CompletableFuture<Object>> inflight = new ConcurrentHashMap<>();

    private final int maximumInflight;

    private final Duration timeout;

    private final LongAdder reused = new LongAdder();

    private final LongAdder timedOut = new LongAdder();

    private final LongAdder rejected = new LongAdder();

    public AsyncSingleFlight(int maximumInflight, Duration timeout) {
        this.maximumInflight = maximumInflight;
        this.timeout = timeout;
    }

    @SuppressWarnings("unchecked")
    public <T> CompletionStage<T> execute(String key, Supplier<CompletionStage<T>> loader) {
        CompletableFuture<Object> existing = inflight.get(key);
        if (existing != null) {
            reused.increment();
            return existing.thenApply(value -> (T) value);
        }
        if (inflight.size() >= maximumInflight) {
            rejected.increment();
            return CompletableFuture.failedStage(new IllegalStateException("并发合并容量已满"));
        }
        CompletableFuture<Object> promise = new CompletableFuture<>();
        existing = inflight.putIfAbsent(key, promise);
        if (existing != null) {
            reused.increment();
            return existing.thenApply(value -> (T) value);
        }
        try {
            loader.get()
                .toCompletableFuture()
                .orTimeout(timeout.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)
                .whenComplete((value, failure) -> {
                    try {
                        if (failure == null)
                            promise.complete(value);
                        else {
                            if (isTimeout(failure))
                                timedOut.increment();
                            promise.completeExceptionally(failure);
                        }
                    }
                    finally {
                        inflight.remove(key, promise);
                    }
                });
        }
        catch (Throwable failure) {
            inflight.remove(key, promise);
            promise.completeExceptionally(failure);
        }
        return promise.thenApply(value -> (T) value);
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

    private boolean isTimeout(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof java.util.concurrent.TimeoutException)
                return true;
            current = current.getCause();
        }
        return false;
    }

}
