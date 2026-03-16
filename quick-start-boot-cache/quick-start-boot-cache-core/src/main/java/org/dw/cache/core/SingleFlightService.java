package org.dw.cache.core;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 单机 single-flight 服务。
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
