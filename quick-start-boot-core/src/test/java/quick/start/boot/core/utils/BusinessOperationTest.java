package quick.start.boot.core.utils;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import quick.start.boot.core.context.TTLContext;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BusinessOperationTest {

    @Test
    void shouldUseDefaultExecutorForSimpleSupply() {
        CompletableFuture<Integer> future = BusinessOperation.supplyAsync(() -> 21 * 2);

        assertThat(future.join()).isEqualTo(42);
    }

    @Test
    void shouldRouteTaskToSpecifiedExecutorAndInvokeCallback() throws Exception {
        AtomicReference<String> threadName = new AtomicReference<>();
        AtomicReference<Integer> callbackResult = new AtomicReference<>();
        ExecutorService executor = newSingleThreadExecutor("business-operation-custom-");

        try {
            CompletableFuture<Integer> future = BusinessOperation.using(executor)
                    .supply(() -> {
                        threadName.set(Thread.currentThread().getName());
                        return 12;
                    }, (result, error) -> callbackResult.set(result));

            assertThat(future.get(1, TimeUnit.SECONDS)).isEqualTo(12);
            assertThat(threadName.get()).startsWith("business-operation-custom-");
            assertThat(callbackResult.get()).isEqualTo(12);
        } finally {
            shutdown(executor);
        }
    }

    @Test
    void shouldMapUnderlyingExceptionToBusinessException() {
        CompletableFuture<Integer> future = BusinessOperation.async()
                .mapException(ex -> new IllegalArgumentException("wrapped: " + ex.getMessage(), ex))
                .supply(() -> {
                    throw new IllegalStateException("boom");
                });

        assertThatThrownBy(future::join)
                .hasCauseInstanceOf(IllegalArgumentException.class)
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasMessageContaining("wrapped: boom");
    }

    @Test
    void shouldPropagateMdcByDefault() {
        MDC.put("traceId", "trace-123");
        try {
            CompletableFuture<String> future = BusinessOperation.async()
                    .supply(() -> MDC.get("traceId"));

            assertThat(future.join()).isEqualTo("trace-123");
        } finally {
            MDC.clear();
        }
    }

    @Test
    void shouldPropagateAndCleanTtlContextWhenThreadPoolThreadIsReused() throws Exception {
        ExecutorService executor = newSingleThreadExecutor("business-operation-ttl-");

        try {
            assertThat(BusinessOperation.using(executor).supply(() -> TTLContext.get("traceId"))
                    .get(1, TimeUnit.SECONDS)).isNull();

            TTLContext.put("traceId", "parent-trace");
            CompletableFuture<String> firstFuture = BusinessOperation.using(executor)
                    .supply(() -> {
                        String traceId = TTLContext.get("traceId");
                        TTLContext.put("traceId", "worker-trace");
                        TTLContext.put("workerOnly", "worker-value");
                        return traceId;
                    });

            assertThat(firstFuture.get(1, TimeUnit.SECONDS)).isEqualTo("parent-trace");
            String parentTraceId = TTLContext.get("traceId");
            assertThat(parentTraceId).isEqualTo("parent-trace");
            assertThat(TTLContext.containsKey("workerOnly")).isFalse();

            TTLContext.clear();
            CompletableFuture<Boolean> secondFuture = BusinessOperation.using(executor)
                    .supply(() -> TTLContext.containsKey("traceId") || TTLContext.containsKey("workerOnly"));

            assertThat(secondFuture.get(1, TimeUnit.SECONDS)).isFalse();
        } finally {
            TTLContext.clear();
            shutdown(executor);
        }
    }

    @Test
    void shouldTimeoutAndCancelInterruptibleTaskWhenConfigured() throws Exception {
        ExecutorService executor = newSingleThreadExecutor("business-operation-timeout-");
        CountDownLatch started = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean(false);

        try {
            CompletableFuture<Integer> future = BusinessOperation.using(executor)
                    .timeout(30, TimeUnit.MILLISECONDS)
                    .cancelOnTimeout()
                    .supply(() -> {
                        started.countDown();
                        try {
                            while (true) {
                                TimeUnit.SECONDS.sleep(1);
                            }
                        } catch (InterruptedException ex) {
                            interrupted.set(true);
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("interrupted", ex);
                        }
                    });

            assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(future::join)
                    .hasCauseInstanceOf(BusinessOperation.BusinessOperationTimeoutException.class);

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            while (!interrupted.get() && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }
            assertThat(interrupted.get()).isTrue();
        } finally {
            shutdown(executor);
        }
    }

    @Test
    void shouldRunRunnableWithoutResult() {
        AtomicReference<String> marker = new AtomicReference<>();

        CompletableFuture<Void> future = BusinessOperation.async()
                .run(() -> marker.set("done"));

        future.join();
        assertThat(marker.get()).isEqualTo("done");
    }

    private static ExecutorService newSingleThreadExecutor(String namePrefix) {
        return Executors.newSingleThreadExecutor(new NamedThreadFactory(namePrefix));
    }

    private static void shutdown(ExecutorService executor) throws InterruptedException {
        executor.shutdownNow();
        assertThat(executor.awaitTermination(1, TimeUnit.SECONDS)).isTrue();
    }

    private static final class NamedThreadFactory implements ThreadFactory {

        private final String namePrefix;

        private NamedThreadFactory(String namePrefix) {
            this.namePrefix = namePrefix;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, this.namePrefix + "1");
            thread.setDaemon(true);
            return thread;
        }
    }
}
