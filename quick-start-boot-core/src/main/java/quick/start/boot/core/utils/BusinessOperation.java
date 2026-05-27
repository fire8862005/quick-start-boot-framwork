/*
 * Copyright 2024 FA-Software (Shanghai) Co., Ltd. All Rights Reserved.
 *
 * Licensed under the FA-Software License, Version 1.0;
 * https://www.fa-software.com/licenses/LICENSE-1.0
 */
package quick.start.boot.core.utils;

import com.alibaba.ttl.TtlRunnable;
import jakarta.annotation.Nullable;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.*;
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
 * <p>
 * 基础示例：
 * <pre>{@code
 * CompletableFuture<String> future = BusinessOperation.async()
 *         .timeout(3, TimeUnit.SECONDS)
 *         .mapException(ex -> new IllegalStateException("异步任务失败", ex))
 *         .supply(() -> remoteClient.query());
 * }</pre>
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
     * <p>
     * 默认执行器适合轻量、无专属线程池要求的后台任务；任务提交时会捕获 TTL 上下文，
     * 并默认透传提交线程的 MDC，任务结束后恢复工作线程原有 MDC。
     * <pre>{@code
     * CompletableFuture<Integer> future = BusinessOperation.async()
     *         .supply(() -> 21 * 2);
     * }</pre>
     *
     * @return 使用默认执行器的异步执行规范
     */
    public static ExecutionSpec async() {
        return new ExecutionSpec(DEFAULT_EXECUTOR, null, false, Function.identity(), true);
    }

    /**
     * 使用指定执行器创建异步执行规范。
     * <p>
     * 适合需要路由到业务专属线程池、限流线程池或测试线程池的场景；调用方仍由本工具统一处理
     * TTL 上下文、MDC、超时和异常映射。
     * <pre>{@code
     * ExecutorService executor = Executors.newFixedThreadPool(4);
     * CompletableFuture<String> future = BusinessOperation.using(executor)
     *         .supply(() -> orderService.load(orderId));
     * }</pre>
     *
     * @param executor 实际承载任务的执行器，不能为 {@code null}
     * @return 使用指定执行器的异步执行规范
     */
    public static ExecutionSpec using(Executor executor) {
        return new ExecutionSpec(Objects.requireNonNull(executor, "执行器不能为 null"),
                null, false, Function.identity(), true);
    }

    /**
     * 默认执行器下的简化入口。
     * <p>
     * 当不需要配置超时、异常映射或回调时，可直接提交有返回值任务。
     * <pre>{@code
     * CompletableFuture<User> future = BusinessOperation.supplyAsync(() -> userService.getById(userId));
     * }</pre>
     *
     * @param action 有返回值的异步任务，不能为 {@code null}
     * @param <R> 返回值类型
     * @return 代表异步执行结果的 {@link CompletableFuture}
     */
    public static <R> CompletableFuture<R> supplyAsync(Supplier<R> action) {
        return async().supply(action);
    }

    /**
     * 默认执行器下的简化入口。
     * <p>
     * 当任务只产生副作用、不需要返回值时，可直接提交 {@link Runnable}。
     * <pre>{@code
     * CompletableFuture<Void> future = BusinessOperation.runAsync(() -> auditService.record(event));
     * }</pre>
     *
     * @param action 无返回值的异步任务，不能为 {@code null}
     * @return 代表任务完成状态的 {@link CompletableFuture}
     */
    public static CompletableFuture<Void> runAsync(Runnable action) {
        return async().run(action);
    }

    /**
     * 统一的异步执行规范。
     * <p>
     * 该对象不可变；每次链式配置都会返回新的规范实例，避免多个调用方共享同一个可变配置。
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
         * <p>
         * 超时只影响返回的 {@link CompletableFuture} 完成状态；若还需要尝试中断底层任务，
         * 需要继续调用 {@link #cancelOnTimeout()}。
         * <pre>{@code
         * CompletableFuture<String> future = BusinessOperation.async()
         *         .timeout(500, TimeUnit.MILLISECONDS)
         *         .supply(() -> remoteClient.query());
         * }</pre>
         *
         * @param timeout 超时时长，必须大于 0
         * @param timeUnit 超时时间单位，不能为 {@code null}
         * @return 带超时策略的新执行规范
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
         * <pre>{@code
         * CompletableFuture<Void> future = BusinessOperation.async()
         *         .timeout(1, TimeUnit.SECONDS)
         *         .cancelOnTimeout()
         *         .run(() -> blockingJob.execute());
         * }</pre>
         *
         * @return 开启超时取消的新执行规范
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
         * <p>
         * 转换器返回 {@code null} 时会保留原异常；返回非空异常时，返回的 {@link CompletableFuture}
         * 会以转换后的异常完成。
         * <pre>{@code
         * CompletableFuture<Order> future = BusinessOperation.async()
         *         .mapException(ex -> new IllegalArgumentException("订单查询失败", ex))
         *         .supply(() -> orderService.get(orderId));
         * }</pre>
         *
         * @param exceptionMapper 异常转换器，不能为 {@code null}
         * @return 带异常转换器的新执行规范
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
         * <p>
         * TTL 上下文仍会通过 {@link TtlRunnable} 按提交时快照传递；这里只控制 SLF4J MDC。
         * <pre>{@code
         * CompletableFuture<Void> future = BusinessOperation.async()
         *         .withoutMdcPropagation()
         *         .run(() -> backgroundMetricReporter.flush());
         * }</pre>
         *
         * @return 关闭 MDC 透传的新执行规范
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

        /**
         * 提交有返回值的异步任务。
         * <p>
         * 任务会在规范指定的执行器中运行，返回值或异常通过 {@link CompletableFuture} 暴露给调用方。
         * <pre>{@code
         * CompletableFuture<String> future = BusinessOperation.using(executor)
         *         .supply(() -> inventoryService.reserve(sku));
         * }</pre>
         *
         * @param action 有返回值的异步任务，不能为 {@code null}
         * @param <R> 返回值类型
         * @return 代表异步执行结果的 {@link CompletableFuture}
         */
        public <R> CompletableFuture<R> supply(Supplier<R> action) {
            return submit(Objects.requireNonNull(action, "异步任务不能为 null")::get, null);
        }

        /**
         * 提交有返回值的异步任务，并在完成时触发回调。
         * <p>
         * 回调通过 {@link CompletableFuture#whenComplete(BiConsumer)} 注册，执行线程遵循
         * {@code CompletableFuture} 的完成语义：如果任务完成时已经注册回调，通常由完成任务的线程触发；
         * 如果任务已完成后再注册，则可能由注册回调的线程触发。
         * <pre>{@code
         * CompletableFuture<String> future = BusinessOperation.async()
         *         .supply(() -> reportService.build(),
         *                 (result, error) -> log.info("report finished", error));
         * }</pre>
         *
         * @param action 有返回值的异步任务，不能为 {@code null}
         * @param callback 完成回调，可接收结果或异常
         * @param <R> 返回值类型
         * @return 代表异步执行结果的 {@link CompletableFuture}
         */
        public <R> CompletableFuture<R> supply(Supplier<R> action,
                                               @Nullable BiConsumer<? super R, ? super Throwable> callback) {
            return submit(Objects.requireNonNull(action, "异步任务不能为 null")::get, callback);
        }

        /**
         * 提交无返回值的异步任务。
         * <p>
         * 适合发送通知、写审计日志、刷新缓存等只关心完成状态的操作。
         * <pre>{@code
         * CompletableFuture<Void> future = BusinessOperation.async()
         *         .run(() -> cacheRefresher.refresh(cacheName));
         * }</pre>
         *
         * @param action 无返回值的异步任务，不能为 {@code null}
         * @return 代表任务完成状态的 {@link CompletableFuture}
         */
        public CompletableFuture<Void> run(Runnable action) {
            return submit(() -> {
                Objects.requireNonNull(action, "异步任务不能为 null").run();
                return null;
            }, null);
        }

        /**
         * 提交无返回值的异步任务，并在完成时触发回调。
         * <p>
         * 回调中的结果固定为 {@code null}；异常参数用于判断任务是否失败或超时。
         * <pre>{@code
         * CompletableFuture<Void> future = BusinessOperation.async()
         *         .run(() -> notificationService.send(message),
         *                 (ignored, error) -> metrics.recordSendResult(error == null));
         * }</pre>
         *
         * @param action 无返回值的异步任务，不能为 {@code null}
         * @param callback 完成回调，可接收异常
         * @return 代表任务完成状态的 {@link CompletableFuture}
         */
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

            this.executor.execute(TtlRunnable.get(futureTask));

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

        /**
         * 根据触发的超时策略创建异常。
         *
         * @param timeout 触发超时的时长
         */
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
