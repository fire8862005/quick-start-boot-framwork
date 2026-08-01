package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

class CacheLoadExecutorTest {

    @Test
    void shouldCancelLoaderWhenTimeoutExpires() {
        var executorService = Executors.newSingleThreadExecutor();
        CacheLoadExecutor executor = new CacheLoadExecutor(executorService);
        AtomicBoolean interrupted = new AtomicBoolean();

        assertThatThrownBy(() -> executor.execute(() -> {
            try {
                Thread.sleep(10_000L);
            }
            catch (InterruptedException exception) {
                interrupted.set(true);
                Thread.currentThread().interrupt();
            }
            return "late";
        }, Duration.ofMillis(30))).isInstanceOf(java.util.concurrent.TimeoutException.class);

        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(1)).untilTrue(interrupted);
        executorService.shutdownNow();
    }

}
