package org.dw.cache.reactive;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.concurrent.atomic.LongAdder;

import reactor.core.publisher.Mono;

/**
 * 响应式单机并发合并器。
 * <p>
 * 注册和回源均延迟到订阅阶段，单个跟随者取消不会取消负责人任务。
 */
public final class ReactiveSingleFlight {

    private final ConcurrentHashMap<String, Mono<Object>> inflight = new ConcurrentHashMap<>();

    private final int maximumInflight;

    private final Duration timeout;

    private final LongAdder reused = new LongAdder();

    private final LongAdder timedOut = new LongAdder();

    private final LongAdder rejected = new LongAdder();

    public ReactiveSingleFlight(int maximumInflight, Duration timeout) {
        this.maximumInflight = maximumInflight;
        this.timeout = timeout;
    }

    @SuppressWarnings("unchecked")
    public <T> Mono<T> execute(String key, Supplier<Mono<T>> loader) {
        return Mono.defer(() -> {
            Mono<Object> existing = inflight.get(key);
            if (existing != null) {
                reused.increment();
                return (Mono<T>) (Mono<?>) existing;
            }
            if (inflight.size() >= maximumInflight) {
                rejected.increment();
                return Mono.error(new IllegalStateException("并发合并容量已满"));
            }
            AtomicReference<Mono<Object>> reference = new AtomicReference<>();
            Mono<Object> created = Mono.defer(loader)
                .timeout(timeout)
                .cast(Object.class)
                .doOnSuccess(value -> inflight.remove(key, reference.get()))
                .doOnError(failure -> {
                    if (failure instanceof java.util.concurrent.TimeoutException)
                        timedOut.increment();
                    inflight.remove(key, reference.get());
                })
                .cache();
            reference.set(created);
            Mono<Object> raced = inflight.putIfAbsent(key, created);
            if (raced != null)
                reused.increment();
            return (Mono<T>) (Mono<?>) (raced == null ? created : raced);
        });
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
