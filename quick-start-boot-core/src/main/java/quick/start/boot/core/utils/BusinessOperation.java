/*
 * Copyright 2024 FA-Software (Shanghai) Co., Ltd. All Rights Reserved.
 *
 * Licensed under the FA-Software License, Version 1.0;
 * https://www.fa-software.com/licenses/LICENSE-1.0
 */
package quick.start.boot.core.utils;

import jakarta.annotation.Nullable;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 统一异步任务执行入口。
 * <p>
 * 这个类不再暴露具体线程池实现，而是把“执行器路由、超时控制、异常转换、MDC 透传”
 * 收敛到一套一致的配置模型中，避免调用方在每处业务代码里重复拼装 CompletableFuture。
 */
public final class BusinessOperation {

    private static final AtomicLong TIMEOUT_THREAD_INDEX = new AtomicLong(1);

    private static final Executor DEFAULT_EXECUTOR = ForkJoinPool.commonPool();

    /**
     * 超时调度与业务执行分离，避免超时控制反向占用业务线程池。
     */
    private static final ScheduledExecutorService TIMEOUT_SCHEDULER =
            Executors.newSingleThreadScheduledExecutor(new TimeoutThreadFactory());

    private BusinessOperation() {
    }

    /**
     * 使用平台默认执行器创建异步执行规范。
     */
    public static ExecutionSpec async() {
        return new ExecutionSpec(DEFAULT_EXECUTOR, null, false, Function.identity(), true);
    }

    /**
     * 使用指定执行器创建异步执行规范。
     */
    public static ExecutionSpec using(Executor executor) {
        return new ExecutionSpec(Objects.requireNonNull(executor, "执行器不能为 null"),
                null, false, Function.identity(), true);
    }

    /**
     * 默认执行器下的简化入口。
     */
    public static <R> CompletableFuture<R> supplyAsync(Supplier<R> action) {
        return async().supply(action);
    }

    /**
     * 默认执行器下的简化入口。
     */
    public static CompletableFuture<Void> runAsync(Runnable action) {
        return async().run(action);
    }

    /**
     * 统一的异步执行规范。
     */
    public static final class ExecutionSpec {

        private final Executor executor;

        @Nullable
        private final Duration timeout;

        private final boolean cancelOnTimeout;

        private final Function<Throwable, ? extends Throwable> exceptionMapper;

        private final boolean propagateMdc;

        private ExecutionSpec(Executor executor,
                              @Nullable Duration timeout,
                              boolean cancelOnTimeout,
                              Function<Throwable, ? extends Throwable> exceptionMapper,
                              boolean propagateMdc) {
            this.executor = executor;
            this.timeout = timeout;
            this.cancelOnTimeout = cancelOnTimeout;
            this.exceptionMapper = exceptionMapper;
            this.propagateMdc = propagateMdc;
        }

        /**
         * 为任务附加统一超时策略。
         */
        public ExecutionSpec timeout(long timeout, TimeUnit timeUnit) {
            if (timeout <= 0) {
                throw new IllegalArgumentException("超时时间必须大于 0");
            }
            return new ExecutionSpec(
                    this.executor,
                    Duration.ofNanos(timeUnit.toNanos(timeout)),
                    this.cancelOnTimeout,
                    this.exceptionMapper,
                    this.propagateMdc
            );
        }

        /**
         * 超时后主动尝试取消底层任务。
         * <p>
         * 只有任务本身可中断或执行器接受取消时，底层任务才会真正停止。
         */
        public ExecutionSpec cancelOnTimeout() {
            return new ExecutionSpec(
                    this.executor,
                    this.timeout,
                    true,
                    this.exceptionMapper,
                    this.propagateMdc
            );
        }

        /**
         * 统一异常转换，便于把底层异常映射为业务异常。
         */
        public ExecutionSpec mapException(Function<Throwable, ? extends Throwable> exceptionMapper) {
            return new ExecutionSpec(
                    this.executor,
                    this.timeout,
                    this.cancelOnTimeout,
                    Objects.requireNonNull(exceptionMapper, "异常转换器不能为 null"),
                    this.propagateMdc
            );
        }

        /**
         * 关闭 MDC 透传；适用于明确不希望继承提交线程日志上下文的场景。
         */
        public ExecutionSpec withoutMdcPropagation() {
            return new ExecutionSpec(
                    this.executor,
                    this.timeout,
                    this.cancelOnTimeout,
                    this.exceptionMapper,
                    false
            );
        }

        public <R> CompletableFuture<R> supply(Supplier<R> action) {
            return submit(Objects.requireNonNull(action, "异步任务不能为 null")::get, null);
        }

        public <R> CompletableFuture<R> supply(Supplier<R> action,
                                               @Nullable BiConsumer<? super R, ? super Throwable> callback) {
            return submit(Objects.requireNonNull(action, "异步任务不能为 null")::get, callback);
        }

        public CompletableFuture<Void> run(Runnable action) {
            return submit(() -> {
                Objects.requireNonNull(action, "异步任务不能为 null").run();
                return null;
            }, null);
        }

        public CompletableFuture<Void> run(Runnable action,
                                           @Nullable BiConsumer<? super Void, ? super Throwable> callback) {
            return submit(() -> {
                Objects.requireNonNull(action, "异步任务不能为 null").run();
                return null;
            }, callback);
        }

        private <R> CompletableFuture<R> submit(Callable<R> task,
                                                @Nullable BiConsumer<? super R, ? super Throwable> callback) {
            CompletableFuture<R> future = new CompletableFuture<>();
            Map<String, String> capturedMdc = this.propagateMdc ? MDC.getCopyOfContextMap() : null;
            AtomicReference<ScheduledFuture<?>> timeoutRef = new AtomicReference<>();

            FutureTask<Void> futureTask = new FutureTask<>(() -> {
                Map<String, String> previousMdc = MDC.getCopyOfContextMap();
                try {
                    restoreMdc(capturedMdc);
                    if (!future.isDone()) {
                        future.complete(task.call());
                    }
                } catch (Throwable ex) {
                    if (!future.isDone()) {
                        future.completeExceptionally(applyExceptionMapping(ex));
                    }
                } finally {
                    ScheduledFuture<?> timeoutFuture = timeoutRef.get();
                    if (timeoutFuture != null) {
                        timeoutFuture.cancel(false);
                    }
                    restoreMdc(previousMdc);
                }
            }, null);

            this.executor.execute(futureTask);

            if (this.timeout != null) {
                ScheduledFuture<?> timeoutFuture = TIMEOUT_SCHEDULER.schedule(() -> {
                    BusinessOperationTimeoutException timeoutException =
                            new BusinessOperationTimeoutException(this.timeout);
                    boolean completed = future.completeExceptionally(timeoutException);
                    if (completed && this.cancelOnTimeout) {
                        futureTask.cancel(true);
                    }
                }, this.timeout.toNanos(), TimeUnit.NANOSECONDS);
                timeoutRef.set(timeoutFuture);
            }

            if (callback != null) {
                future.whenComplete(callback);
            }
            return future;
        }

        private Throwable applyExceptionMapping(Throwable throwable) {
            Throwable mapped = this.exceptionMapper.apply(throwable);
            return mapped != null ? mapped : throwable;
        }
    }

    /**
     * 平台统一的超时异常类型，便于调用方区分“业务失败”和“执行超时”。
     */
    public static class BusinessOperationTimeoutException extends TimeoutException {

        public BusinessOperationTimeoutException(Duration timeout) {
            super("异步任务执行超时，超过限制: " + timeout.toMillis() + " ms");
        }
    }

    private static void restoreMdc(@Nullable Map<String, String> contextMap) {
        if (contextMap == null || contextMap.isEmpty()) {
            MDC.clear();
            return;
        }
        MDC.setContextMap(contextMap);
    }

    private static final class TimeoutThreadFactory implements ThreadFactory {

        @Override
        public Thread newThread(@NonNull Runnable runnable) {
            Thread thread = new Thread(runnable, "business-operation-timeout-" + TIMEOUT_THREAD_INDEX.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }
}
