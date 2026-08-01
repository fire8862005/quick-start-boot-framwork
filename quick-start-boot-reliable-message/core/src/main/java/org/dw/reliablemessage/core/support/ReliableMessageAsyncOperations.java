package org.dw.reliablemessage.core.support;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import quick.start.boot.core.utils.BusinessOperation;

/**
 * 可靠消息内部异步任务入口。
 */
public final class ReliableMessageAsyncOperations {

    private ReliableMessageAsyncOperations() {
    }

    public static <T> CompletableFuture<T> supply(Executor executor, Supplier<T> supplier) {
        return BusinessOperation.using(executor).supply(supplier);
    }

    public static CompletableFuture<Void> runDelayed(long delay, TimeUnit unit, Runnable runnable) {
        return BusinessOperation.using(CompletableFuture.delayedExecutor(delay, unit)).run(runnable);
    }

    public static CompletableFuture<Void> runDelayed(long delay, TimeUnit unit, Executor executor, Runnable runnable) {
        return BusinessOperation.using(CompletableFuture.delayedExecutor(delay, unit, executor)).run(runnable);
    }

}
