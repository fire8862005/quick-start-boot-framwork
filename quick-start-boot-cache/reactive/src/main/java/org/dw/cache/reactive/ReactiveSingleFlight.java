package org.dw.cache.reactive;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.concurrent.atomic.LongAdder;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 响应式单机并发合并器。
 * <p>
 * 注册和回源均延迟到订阅阶段，单个跟随者取消不会取消负责人任务；当全部订阅者都取消时，取消上游任务并清理运行中记录。
 */
public final class ReactiveSingleFlight {

    private final ConcurrentHashMap<String, Flux<Object>> inflight = new ConcurrentHashMap<>();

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
            Flux<Object> existing = inflight.get(key);
            if (existing != null) {
                reused.increment();
                return (Mono<T>) (Mono<?>) existing.next();
            }
            if (inflight.size() >= maximumInflight) {
                rejected.increment();
                return Mono.error(new IllegalStateException("并发合并容量已满"));
            }
            AtomicReference<Flux<Object>> reference = new AtomicReference<>();
            Flux<Object> created = Mono.defer(loader).timeout(timeout).cast(Object.class).doOnError(failure -> {
                if (failure instanceof java.util.concurrent.TimeoutException) {
                    timedOut.increment();
                }
            }).doFinally(signalType -> inflight.remove(key, reference.get())).flux().replay(1).refCount(1);
            reference.set(created);
            Flux<Object> raced = inflight.putIfAbsent(key, created);
            if (raced != null) {
                reused.increment();
            }
            return (Mono<T>) (Mono<?>) (raced == null ? created : raced).next();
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
