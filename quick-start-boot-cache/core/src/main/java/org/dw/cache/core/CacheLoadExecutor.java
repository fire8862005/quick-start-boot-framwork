package org.dw.cache.core;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.dw.cache.api.port.CacheValueLoader;

/**
 * 同步回源受管执行器。
 *
 * <p>
 * 同步调用仍会等待业务结果，但 loader 在独立受管线程中运行，因此超时后可以中断任务并及时释放租约和 single-flight 记录。
 * </p>
 */
public final class CacheLoadExecutor {

    private final ExecutorService executorService;

    public CacheLoadExecutor(ExecutorService executorService) {
        this.executorService = Objects.requireNonNull(executorService, "回源执行器不能为空");
    }

    public <T> T execute(CacheValueLoader<T> loader, Duration timeout) throws Exception {
        var future = executorService.submit(loader::load);
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }
        catch (TimeoutException timeoutException) {
            future.cancel(true);
            throw timeoutException;
        }
        catch (ExecutionException executionException) {
            Throwable cause = executionException.getCause();
            if (cause instanceof RuntimeException runtimeException)
                throw runtimeException;
            if (cause instanceof Error error)
                throw error;
            throw new IllegalStateException("缓存回源执行失败", cause);
        }
    }

}
