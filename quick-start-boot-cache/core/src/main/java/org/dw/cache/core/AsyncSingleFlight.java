package org.dw.cache.core;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * 异步单机并发合并器。
 */
public final class AsyncSingleFlight {

    private final ConcurrentHashMap<String, InFlightCall> inflight = new ConcurrentHashMap<>();

    private final int maximumInflight;

    private final Duration timeout;

    private final LongAdder reused = new LongAdder();

    private final LongAdder timedOut = new LongAdder();

    private final LongAdder rejected = new LongAdder();

    public AsyncSingleFlight(int maximumInflight, Duration timeout) {
        this.maximumInflight = maximumInflight;
        this.timeout = timeout;
    }

    public <T> CompletionStage<T> execute(String key, Supplier<CompletionStage<T>> loader) {
        while (true) {
            InFlightCall existing = inflight.get(key);
            if (existing != null) {
                if (existing.tryAcquireCaller()) {
                    reused.increment();
                    return subscribe(key, existing);
                }
                inflight.remove(key, existing);
                continue;
            }
            if (inflight.size() >= maximumInflight) {
                rejected.increment();
                return CompletableFuture.failedStage(new IllegalStateException("并发合并容量已满"));
            }
            InFlightCall call = new InFlightCall();
            existing = inflight.putIfAbsent(key, call);
            if (existing != null) {
                if (existing.tryAcquireCaller()) {
                    reused.increment();
                    return subscribe(key, existing);
                }
                continue;
            }
            CompletableFuture<T> leaderSubscriber = subscribe(key, call);
            try {
                CompletionStage<T> upstream = loader.get();
                call.setUpstream(upstream);
                if (call.isCancelled()) {
                    cancelStage(upstream);
                    return leaderSubscriber;
                }
                upstream.toCompletableFuture()
                    .orTimeout(timeout.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)
                    .whenComplete((value, failure) -> {
                        try {
                            if (failure == null) {
                                call.promise.complete(value);
                            }
                            else {
                                if (isTimeout(failure)) {
                                    timedOut.increment();
                                    cancelStage(upstream);
                                }
                                call.promise.completeExceptionally(failure);
                            }
                        }
                        finally {
                            inflight.remove(key, call);
                        }
                    });
            }
            catch (Throwable failure) {
                inflight.remove(key, call);
                call.promise.completeExceptionally(failure);
            }
            return leaderSubscriber;
        }
    }

    @SuppressWarnings("unchecked")
    private <T> CompletableFuture<T> subscribe(String key, InFlightCall call) {
        CompletableFuture<T> subscriber = new CompletableFuture<>();
        call.promise.whenComplete((value, failure) -> {
            if (failure == null) {
                subscriber.complete((T) value);
            }
            else {
                subscriber.completeExceptionally(failure);
            }
        });
        subscriber.whenComplete((ignored, failure) -> {
            if (subscriber.isCancelled() && call.releaseCaller()) {
                inflight.remove(key, call);
                cancelStage(call.upstream.get());
                call.promise.cancel(true);
            }
        });
        return subscriber;
    }

    private static void cancelStage(CompletionStage<?> stage) {
        if (stage instanceof Future<?> future) {
            future.cancel(true);
        }
    }

    private static final class InFlightCall {

        final CompletableFuture<Object> promise = new CompletableFuture<>();

        final AtomicInteger activeCallers = new AtomicInteger(1);

        final AtomicReference<CompletionStage<?>> upstream = new AtomicReference<>();

        boolean tryAcquireCaller() {
            while (true) {
                int current = activeCallers.get();
                if (current <= 0) {
                    return false;
                }
                if (activeCallers.compareAndSet(current, current + 1)) {
                    return true;
                }
            }
        }

        boolean releaseCaller() {
            return activeCallers.decrementAndGet() == 0;
        }

        boolean isCancelled() {
            return activeCallers.get() <= 0 || promise.isCancelled();
        }

        void setUpstream(CompletionStage<?> stage) {
            upstream.set(stage);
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
