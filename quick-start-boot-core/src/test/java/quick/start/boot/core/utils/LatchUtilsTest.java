package quick.start.boot.core.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class LatchUtilsTest {

    @Test
    void shouldReturnTrueWhenNoTasksSubmitted() {
        assertThat(LatchUtils.waitFor(1, TimeUnit.MILLISECONDS)).isTrue();
    }

    @Test
    void shouldExecuteSubmittedTasksAndClearThreadLocal() {
        AtomicInteger handledCount = new AtomicInteger();
        Executor executor = Runnable::run;

        LatchUtils.submitTask(executor, handledCount::incrementAndGet);
        LatchUtils.submitTask(executor, handledCount::incrementAndGet);

        assertThat(LatchUtils.waitFor(1, TimeUnit.SECONDS)).isTrue();
        assertThat(handledCount.get()).isEqualTo(2);

        // waitFor 内部会清理 ThreadLocal；再次调用应走“无任务”分支直接返回 true
        assertThat(LatchUtils.waitFor(1, TimeUnit.MILLISECONDS)).isTrue();
    }

    @Test
    void shouldReturnFalseWhenTimeoutBeforeTasksFinish() throws Exception {
        ExecutorService executorService = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable);
            thread.setDaemon(true);
            thread.setName("latch-utils-test");
            return thread;
        });

        AtomicInteger handledCount = new AtomicInteger();
        AtomicInteger releaseSignal = new AtomicInteger();

        try {
            LatchUtils.submitTask(executorService, () -> {
                while (releaseSignal.get() == 0) {
                    Thread.onSpinWait();
                }
                handledCount.incrementAndGet();
            });

            boolean result = LatchUtils.waitFor(5, TimeUnit.MILLISECONDS);
            assertThat(result).isFalse();

            releaseSignal.incrementAndGet();
        }
        finally {
            executorService.shutdown();
            assertThat(executorService.awaitTermination(2, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(handledCount.get()).isEqualTo(1);
    }

    @Test
    void shouldReturnFalseWhenAwaitInterrupted() {
        AtomicInteger handledCount = new AtomicInteger();
        Executor executor = Runnable::run;

        LatchUtils.submitTask(executor, handledCount::incrementAndGet);

        Thread.currentThread().interrupt();
        try {
            assertThat(LatchUtils.waitFor(1, TimeUnit.SECONDS)).isFalse();
        }
        finally {
            Thread.interrupted();
        }

        assertThat(handledCount.get()).isEqualTo(1);
    }

}
