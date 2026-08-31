package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.reliablemessage.core.support.ReliableMessageAsyncOperations;

/**
 * 消费侧通用租约守卫。
 * <p>
 * claim 与 retry 的状态提交都依赖“当前 owner 仍有效”这个前置条件；这里统一负责周期续租和失效检查， 避免两条链路复制同一套并发控制逻辑后产生语义漂移。
 */
final class LeaseGuard implements AutoCloseable {

    @FunctionalInterface
    interface RenewableLease {

        /**
         * 刷新租约。
         * @return true 表示当前 owner 仍持有租约
         */
        boolean renew();

    }

    private final ScheduledExecutorService scheduler;

    private final AtomicReference<CompletableFuture<?>> renewFutureRef;

    private final AtomicBoolean active;

    private final AtomicBoolean closed;

    private final String lostMessage;

    private LeaseGuard(ScheduledExecutorService scheduler, AtomicReference<CompletableFuture<?>> renewFutureRef,
            AtomicBoolean active, AtomicBoolean closed, String lostMessage) {
        this.scheduler = scheduler;
        this.renewFutureRef = renewFutureRef;
        this.active = active;
        this.closed = closed;
        this.lostMessage = lostMessage;
    }

    static LeaseGuard start(RenewableLease lease, Duration timeout, String threadName, String lostMessage) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            return new LeaseGuard(null, new AtomicReference<>(), new AtomicBoolean(true), new AtomicBoolean(false),
                    lostMessage);
        }
        long renewIntervalMillis = Math.max(100L, Math.min(timeout.toMillis() / 3L, 30_000L));
        AtomicBoolean active = new AtomicBoolean(true);
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, threadName);
            thread.setDaemon(true);
            return thread;
        });
        LeaseGuard leaseGuard = new LeaseGuard(scheduler, new AtomicReference<>(), active, new AtomicBoolean(false),
                lostMessage);
        leaseGuard.scheduleRenew(lease, renewIntervalMillis);
        return leaseGuard;
    }

    private void scheduleRenew(RenewableLease lease, long renewIntervalMillis) {
        if (!active.get() || closed.get() || scheduler == null || scheduler.isShutdown()) {
            return;
        }
        // 每次续租都从当前已恢复的上下文重新提交，确保后续递归任务继续继承同一份 TTL/MDC 快照。
        CompletableFuture<Void> renewFuture = ReliableMessageAsyncOperations.runDelayed(renewIntervalMillis,
                TimeUnit.MILLISECONDS, scheduler, () -> {
                    if (!active.get() || closed.get()) {
                        return;
                    }
                    renew(lease);
                    if (active.get() && !closed.get()) {
                        scheduleRenew(lease, renewIntervalMillis);
                    }
                });
        renewFutureRef.set(renewFuture);
    }

    private void renew(RenewableLease lease) {
        try {
            if (!lease.renew()) {
                active.set(false);
            }
        }
        catch (Exception exception) {
            active.set(false);
        }
    }

    boolean isActive() {
        return active.get();
    }

    void assertActive() {
        if (!active.get()) {
            throw new LeaseLostException(lostMessage);
        }
    }

    @Override
    public void close() {
        closed.set(true);
        Optional.ofNullable(renewFutureRef.get()).ifPresent(future -> future.cancel(true));
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

}
