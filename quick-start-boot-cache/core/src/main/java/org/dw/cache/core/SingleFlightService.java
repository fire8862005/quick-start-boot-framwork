package org.dw.cache.core;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 单机 single-flight 服务。
 * <p>
 * 用于在同一个 JVM 内把同一 storageKey 的并发回源收敛成一次真实加载。
 */
public class SingleFlightService {

    private final ConcurrentHashMap<String, CompletableFuture<Object>> inflight = new ConcurrentHashMap<>();

    public <T> T executeSync(String key, Callable<T> loader) {
        try {
            return executeStage(key, () -> {
                try {
                    return CompletableFuture.completedFuture(loader.call());
                } catch (Exception exception) {
                    return CompletableFuture.failedStage(exception);
                }
            }).toCompletableFuture().join();
        } catch (CompletionException completionException) {
            if (completionException.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw completionException;
        }
    }

    @SuppressWarnings("unchecked")
    public <T> CompletionStage<T> executeStage(String key, Supplier<CompletionStage<T>> loader) {
        CompletableFuture<Object> promise = new CompletableFuture<>();
        CompletableFuture<Object> existing = inflight.putIfAbsent(key, promise);
        if (existing != null) {
            // 后到达的请求直接等待已有 promise 完成，不再重复触发 loader。
            return existing.thenApply(value -> (T) value);
        }
        try {
            CompletionStage<T> stage = loader.get();
            stage.whenComplete((value, failure) -> {
                try {
                    if (failure == null) {
                        promise.complete(value);
                    } else {
                        promise.completeExceptionally(failure);
                    }
                } finally {
                    inflight.remove(key);
                }
            });
            return promise.thenApply(value -> (T) value);
        } catch (Throwable throwable) {
            inflight.remove(key);
            promise.completeExceptionally(throwable);
            return promise.thenApply(value -> (T) value);
        }
    }
}
