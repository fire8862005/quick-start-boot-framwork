package org.dw.cache.core;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

import org.dw.cache.api.port.CacheInvalidationBus;

/**
 * 按存储键分发跨实例缓存变更信号。
 *
 * <p>
 * Redis 广播只用于提前唤醒等待者；调用方仍需重新读取远程缓存，信号丢失时继续依赖固定间隔兜底读取。
 * </p>
 */
public final class CacheChangeSignalHub {

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<Runnable>> listeners = new ConcurrentHashMap<>();

    private final ScheduledExecutorService scheduler;

    public CacheChangeSignalHub(CacheInvalidationBus bus, ScheduledExecutorService scheduler) {
        this.scheduler = java.util.Objects.requireNonNull(scheduler, "缓存信号调度器不能为空");
        java.util.Objects.requireNonNull(bus, "缓存失效总线不能为空").addListener(event -> {
            if (event != null && event.storageKey() != null)
                signal(event.storageKey());
        });
    }

    public Registration register(String storageKey, Runnable listener) {
        CopyOnWriteArrayList<Runnable> keyListeners = listeners.computeIfAbsent(storageKey,
                ignored -> new CopyOnWriteArrayList<>());
        AtomicBoolean active = new AtomicBoolean(true);
        Runnable oneShot = () -> {
            if (active.compareAndSet(true, false))
                listener.run();
        };
        keyListeners.add(oneShot);
        return () -> {
            if (active.compareAndSet(true, false))
                keyListeners.remove(oneShot);
            cleanup(storageKey, keyListeners);
        };
    }

    public CompletionStage<Boolean> awaitAsync(String storageKey, Duration timeout) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        Registration registration = register(storageKey, () -> result.complete(true));
        var timeoutTask = scheduler.schedule(() -> result.complete(false), timeout.toMillis(), TimeUnit.MILLISECONDS);
        result.whenComplete((ignored, failure) -> {
            timeoutTask.cancel(false);
            registration.close();
        });
        return result;
    }

    public boolean awaitSync(String storageKey, Duration timeout) {
        ReentrantLock lock = new ReentrantLock();
        Condition changed = lock.newCondition();
        AtomicBoolean signalled = new AtomicBoolean();
        Registration registration = register(storageKey, () -> {
            lock.lock();
            try {
                signalled.set(true);
                changed.signal();
            }
            finally {
                lock.unlock();
            }
        });
        lock.lock();
        try {
            if (!signalled.get())
                changed.awaitNanos(timeout.toNanos());
            return signalled.get();
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
        finally {
            lock.unlock();
            registration.close();
        }
    }

    public void signal(String storageKey) {
        CopyOnWriteArrayList<Runnable> keyListeners = listeners.remove(storageKey);
        if (keyListeners != null)
            keyListeners.forEach(Runnable::run);
    }

    private void cleanup(String storageKey, CopyOnWriteArrayList<Runnable> keyListeners) {
        if (keyListeners.isEmpty())
            listeners.remove(storageKey, keyListeners);
    }

    @FunctionalInterface
    public interface Registration extends AutoCloseable {

        @Override
        void close();

    }

}
