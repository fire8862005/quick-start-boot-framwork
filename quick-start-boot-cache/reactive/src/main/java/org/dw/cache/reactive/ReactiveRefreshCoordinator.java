package org.dw.cache.reactive;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;

import org.dw.cache.api.port.CacheRefreshWindow;
import org.reactivestreams.Subscription;

import reactor.core.publisher.BaseSubscriber;
import reactor.core.publisher.Mono;

/**
 * 受管的响应式后台刷新协调器。
 *
 * <p>
 * 刷新订阅由该组件集中持有，容器关闭时会取消所有活动任务，不使用无生命周期归属的裸订阅。
 * </p>
 */
public final class ReactiveRefreshCoordinator implements AutoCloseable {

    private final CacheRefreshWindow refreshWindow;

    private final Set<ManagedSubscriber> active = ConcurrentHashMap.newKeySet();

    private final AtomicBoolean closed = new AtomicBoolean();

    private final LongAdder submitted = new LongAdder();

    private final LongAdder succeeded = new LongAdder();

    private final LongAdder failed = new LongAdder();

    private final LongAdder suppressed = new LongAdder();

    public ReactiveRefreshCoordinator(CacheRefreshWindow refreshWindow) {
        this.refreshWindow = java.util.Objects.requireNonNull(refreshWindow, "刷新窗口不能为空");
    }

    public boolean submit(String storageKey, Duration cooldown, Mono<?> refresh) {
        if (closed.get() || !refreshWindow.tryOpen(storageKey, cooldown)) {
            suppressed.increment();
            return false;
        }
        submitted.increment();
        ManagedSubscriber subscriber = new ManagedSubscriber();
        active.add(subscriber);
        refresh.then().subscribeWith(subscriber);
        return true;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            active.forEach(ManagedSubscriber::dispose);
            active.clear();
        }
    }

    public boolean isClosed() {
        return closed.get();
    }

    public int activeCount() {
        return active.size();
    }

    public long submittedCount() {
        return submitted.sum();
    }

    public long succeededCount() {
        return succeeded.sum();
    }

    public long failedCount() {
        return failed.sum();
    }

    public long suppressedCount() {
        return suppressed.sum();
    }

    private final class ManagedSubscriber extends BaseSubscriber<Void> {

        @Override
        protected void hookOnSubscribe(Subscription subscription) {
            requestUnbounded();
        }

        @Override
        protected void hookOnComplete() {
            succeeded.increment();
        }

        @Override
        protected void hookOnError(Throwable throwable) {
            failed.increment();
        }

        @Override
        protected void hookFinally(reactor.core.publisher.SignalType type) {
            active.remove(this);
        }

    }

}
