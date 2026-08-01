package org.dw.cache.core;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;

import org.dw.cache.api.port.CacheRefreshWindow;

/**
 * 受管的逻辑过期刷新提交器。
 *
 * <p>
 * 该组件只负责冷却窗口、执行器生命周期边界和统计，具体回源、租约及写入语义仍由对应执行模型的网关负责。
 * </p>
 */
public final class CacheRefreshCoordinator {

    private final CacheRefreshWindow refreshWindow;

    private final Executor executor;

    private final LongAdder submitted = new LongAdder();

    private final LongAdder succeeded = new LongAdder();

    private final LongAdder failed = new LongAdder();

    private final LongAdder suppressed = new LongAdder();

    public CacheRefreshCoordinator(CacheRefreshWindow refreshWindow, Executor executor) {
        this.refreshWindow = Objects.requireNonNull(refreshWindow, "刷新窗口不能为空");
        this.executor = Objects.requireNonNull(executor, "刷新执行器不能为空");
    }

    public boolean submit(String storageKey, Duration cooldown, Runnable refresh) {
        Objects.requireNonNull(refresh, "刷新任务不能为空");
        if (!refreshWindow.tryOpen(storageKey, cooldown)) {
            suppressed.increment();
            return false;
        }
        submitted.increment();
        executor.execute(() -> {
            try {
                refresh.run();
                succeeded.increment();
            }
            catch (RuntimeException failure) {
                failed.increment();
            }
        });
        return true;
    }

    public boolean submitAsync(String storageKey, Duration cooldown, Supplier<? extends CompletionStage<?>> refresh) {
        Objects.requireNonNull(refresh, "异步刷新任务不能为空");
        if (!refreshWindow.tryOpen(storageKey, cooldown)) {
            suppressed.increment();
            return false;
        }
        submitted.increment();
        executor.execute(() -> {
            try {
                refresh.get().whenComplete((ignored, failure) -> {
                    if (failure == null)
                        succeeded.increment();
                    else
                        failed.increment();
                });
            }
            catch (RuntimeException failure) {
                failed.increment();
            }
        });
        return true;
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

}
