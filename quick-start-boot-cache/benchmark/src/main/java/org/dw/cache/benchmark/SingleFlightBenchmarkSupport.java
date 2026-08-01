package org.dw.cache.benchmark;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.core.SyncSingleFlight;

/**
 * 构造同一时刻到达的请求波次，用于测量并发合并效果和运行中映射清理。
 */
final class SingleFlightBenchmarkSupport implements AutoCloseable {

    private final int concurrency;

    private final ExecutorService executor;

    private final SyncSingleFlight singleFlight;

    SingleFlightBenchmarkSupport(int concurrency) {
        this.concurrency = concurrency;
        this.executor = Executors.newFixedThreadPool(concurrency);
        this.singleFlight = new SyncSingleFlight(concurrency * 2, Duration.ofSeconds(5));
    }

    Result runWave() {
        AtomicInteger loaderCount = new AtomicInteger();
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(concurrency);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        List<CompletableFuture<String>> requests = new ArrayList<>(concurrency);
        for (int index = 0; index < concurrency; index++) {
            requests.add(CompletableFuture.supplyAsync(() -> {
                ready.countDown();
                await(start);
                try {
                    return singleFlight.execute("benchmark-key", () -> {
                        loaderCount.incrementAndGet();
                        // 留出足够重叠窗口，让所有跟随者复用同一个负责人任务。
                        TimeUnit.MILLISECONDS.sleep(20);
                        return "value";
                    });
                }
                catch (Exception exception) {
                    throw new IllegalStateException("并发合并基准执行失败", exception);
                }
            }, executor));
        }
        await(ready);
        start.countDown();
        CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new)).join();
        return new Result(loaderCount.get(), singleFlight.inflightCount(), singleFlight.reusedCount());
    }

    private static void await(java.util.concurrent.CountDownLatch latch) {
        try {
            latch.await();
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待并发基准屏障时被中断", exception);
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }

    record Result(int loaderCount, int inflightCount, long reusedCount) {
    }

}
