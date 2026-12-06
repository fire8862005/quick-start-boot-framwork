package org.dw.cache.reactive;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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
 * 刷新订阅由该组件集中持有，容器关闭时会取消所有活动任务，不使用无生命周期归属的裸订阅。 内部通过显式生命周期状态机协调 {@link #submit} 与
 * {@link #close}：
 * <ul>
 * <li>{@link #close} 第一时间置位关闭标志拒绝后续新提交，避免持续读竞争饿死关闭线程；</li>
 * <li>外部 {@link #close} 不可中断地等待全部在途 {@code subscribeWith} 退出并完成全部快照订阅 {@code dispose()}
 * 后再返回（等待期间若被中断，在清理完成后恢复线程中断标志）；</li>
 * <li>若在 {@code submit} 同步订阅调用栈或 {@code doOnCancel} 回调内同线程重入 {@link #close}，
 * 不会发生锁升级死锁或自锁，待最外层订阅栈退出后立即清理全部已登记订阅；</li>
 * <li>清理阶段即便某个订阅的 {@code dispose()} 抛出 {@link Error} 或 {@link RuntimeException}，
 * 仍会继续取消剩余快照订阅，并在打开完成信号后按原类型传播首个失败。</li>
 * </ul>
 * <strong>设计取舍：</strong>由于外部 {@link #close} 会等待在途同步 {@code subscribeWith} 发起完成， 若上游
 * {@code Mono.defer} 违反响应式非阻塞约定并在同步组装阶段阻塞，关闭会被拖延。
 * </p>
 */
public final class ReactiveRefreshCoordinator implements AutoCloseable {

    private final CacheRefreshWindow refreshWindow;

    private final Object stateLock = new Object();

    private final Set<ManagedSubscriber> active = ConcurrentHashMap.newKeySet();

    private final AtomicBoolean closedFlag = new AtomicBoolean();

    private final ThreadLocal<Integer> threadSubmitDepth = ThreadLocal.withInitial(() -> 0);

    private boolean closed;

    private boolean disposeDone;

    private int inFlightSubmits;

    private int waitingExternalClosers;

    private Thread closingThread;

    private final LongAdder submitted = new LongAdder();

    private final LongAdder succeeded = new LongAdder();

    private final LongAdder failed = new LongAdder();

    private final LongAdder suppressed = new LongAdder();

    public ReactiveRefreshCoordinator(CacheRefreshWindow refreshWindow) {
        this.refreshWindow = java.util.Objects.requireNonNull(refreshWindow, "刷新窗口不能为空");
    }

    public boolean submit(String storageKey, Duration cooldown, Mono<?> refresh) {
        if (closedFlag.get() || !refreshWindow.tryOpen(storageKey, cooldown)) {
            suppressed.increment();
            return false;
        }
        ManagedSubscriber subscriber = new ManagedSubscriber();
        synchronized (stateLock) {
            if (closed) {
                suppressed.increment();
                return false;
            }
            submitted.increment();
            active.add(subscriber);
            inFlightSubmits++;
        }
        int prevDepth = threadSubmitDepth.get();
        threadSubmitDepth.set(prevDepth + 1);
        Throwable subscribeFailure = null;
        try {
            refresh.then().subscribeWith(subscriber);
        }
        catch (Throwable failure) {
            subscribeFailure = failure;
            throw failure;
        }
        finally {
            if (prevDepth == 0) {
                threadSubmitDepth.remove();
            }
            else {
                threadSubmitDepth.set(prevDepth);
            }
            boolean shouldDisposeDeferred = false;
            synchronized (stateLock) {
                inFlightSubmits--;
                if (closed && inFlightSubmits == 0) {
                    stateLock.notifyAll();
                    if (waitingExternalClosers == 0 && !disposeDone && closingThread == null) {
                        shouldDisposeDeferred = true;
                        closingThread = Thread.currentThread();
                    }
                }
            }
            if (shouldDisposeDeferred) {
                try {
                    disposeAllActive();
                }
                catch (Throwable disposeFailure) {
                    if (subscribeFailure != null) {
                        addSuppressedIfDistinct(subscribeFailure, disposeFailure);
                    }
                    else {
                        throw disposeFailure;
                    }
                }
            }
        }
        return true;
    }

    @Override
    public void close() {
        boolean calledFromSubmitStack = threadSubmitDepth.get() > 0;
        boolean becomeCloser = false;
        boolean interrupted = false;
        synchronized (stateLock) {
            if (!closed) {
                closed = true;
                closedFlag.set(true);
            }
            if (closingThread == Thread.currentThread()) {
                return;
            }
            if (calledFromSubmitStack) {
                return;
            }
            waitingExternalClosers++;
            try {
                while (inFlightSubmits > 0) {
                    try {
                        stateLock.wait();
                    }
                    catch (InterruptedException exception) {
                        interrupted = true;
                    }
                }
                if (!disposeDone && closingThread == null) {
                    closingThread = Thread.currentThread();
                    becomeCloser = true;
                }
                else {
                    while (!disposeDone) {
                        try {
                            stateLock.wait();
                        }
                        catch (InterruptedException exception) {
                            interrupted = true;
                        }
                    }
                }
            }
            finally {
                waitingExternalClosers--;
            }
        }
        try {
            if (becomeCloser) {
                disposeAllActive();
            }
        }
        finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void disposeAllActive() {
        Throwable firstFailure = null;
        try {
            while (true) {
                List<ManagedSubscriber> batch;
                synchronized (stateLock) {
                    if (active.isEmpty()) {
                        break;
                    }
                    batch = new ArrayList<>(active);
                    active.clear();
                }
                for (ManagedSubscriber subscriber : batch) {
                    try {
                        subscriber.dispose();
                    }
                    catch (Throwable failure) {
                        if (firstFailure == null) {
                            firstFailure = failure;
                        }
                        else {
                            addSuppressedIfDistinct(firstFailure, failure);
                        }
                    }
                }
            }
        }
        finally {
            synchronized (stateLock) {
                closingThread = null;
                disposeDone = true;
                stateLock.notifyAll();
            }
        }
        if (firstFailure instanceof Error error) {
            throw error;
        }
        if (firstFailure instanceof RuntimeException runtimeException) {
            throw runtimeException;
        }
        if (firstFailure != null) {
            throw new IllegalStateException("取消响应式刷新订阅失败", firstFailure);
        }
    }

    private static void addSuppressedIfDistinct(Throwable primary, Throwable secondary) {
        if (primary != secondary) {
            primary.addSuppressed(secondary);
        }
    }

    public boolean isClosed() {
        return closedFlag.get();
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
