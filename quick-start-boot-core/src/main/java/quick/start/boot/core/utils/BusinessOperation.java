/*
 * Copyright 2024 FA-Software (Shanghai) Co., Ltd. All Rights Reserved.
 *
 * Licensed under the FA-Software License, Version 1.0;
 * https://www.fa-software.com/licenses/LICENSE-1.0
 */
package quick.start.boot.core.utils;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import jakarta.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

/**
 * <p>
 * BusinessOperation .
 * <p>
 * change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2024/4/5    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2024/4/5 10:18
 * @copyright 2024, xxx Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
@Slf4j
public class BusinessOperation {

    /**
     * 异步执行有返回值的任务，并提供回调。
     *
     * @param input                  输入参数
     * @param useDefaultExecutor     是否使用默认线程池
     * @param threadPoolTaskExecutor 自定义线程池（如果useDefaultExecutor为false）
     * @param action                 业务逻辑函数
     * @param callback               结果或异常回调
     * @param <T>                    输入类型
     * @param <R>                    返回类型
     * @return CompletableFuture<R>
     */
    public static <T, R> CompletableFuture<R> submit(
            T input, boolean useDefaultExecutor,
            @Nullable ThreadPoolTaskExecutor threadPoolTaskExecutor,
            Function<T, R> action,
            BiConsumer<? super R, ? super Throwable> callback) {
        if (useDefaultExecutor) {
            return CompletableFuture.supplyAsync(() -> action.apply(input))
                    .whenComplete(callback);
        } else {
            return CompletableFuture.supplyAsync(() -> action.apply(input),
                            Objects.requireNonNull(threadPoolTaskExecutor, "threadPoolTaskExecutor can not be null."))
                    .whenComplete(callback);
        }
    }

    /**
     * 异步执行无返回值的任务，并提供回调。
     *
     * @param input                  输入参数
     * @param useDefaultExecutor     是否使用默认线程池
     * @param threadPoolTaskExecutor 自定义线程池（如果useDefaultExecutor为false）
     * @param action                 业务逻辑消费者
     * @param callback               结果或异常回调
     * @param <T>                    输入类型
     * @return CompletableFuture<Void>
     */
    public static <T> CompletableFuture<Void> execute(
            T input,
            boolean useDefaultExecutor,
            @Nullable ThreadPoolTaskExecutor threadPoolTaskExecutor,
            Consumer<T> action,
            BiConsumer<? super Void, ? super Throwable> callback) {
        if (useDefaultExecutor) {
            return CompletableFuture.runAsync(() -> action.accept(input))
                    .whenComplete(callback);
        } else {
            return CompletableFuture.runAsync(() -> action.accept(input), threadPoolTaskExecutor)
                    .whenComplete(callback);
        }
    }

}
