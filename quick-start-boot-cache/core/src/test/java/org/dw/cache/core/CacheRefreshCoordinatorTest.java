package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CompletableFuture;

import org.dw.cache.api.port.CacheRefreshWindow;
import org.junit.jupiter.api.Test;

class CacheRefreshCoordinatorTest {

    @Test
    void shouldRunRefreshOnceAndTrackLifecycle() throws Exception {
        AtomicInteger opened = new AtomicInteger();
        CacheRefreshWindow window = (key, cooldown) -> opened.incrementAndGet() == 1;
        var executor = Executors.newSingleThreadExecutor();
        CacheRefreshCoordinator coordinator = new CacheRefreshCoordinator(window, executor);
        CountDownLatch completed = new CountDownLatch(1);
        AtomicInteger refreshes = new AtomicInteger();

        assertThat(coordinator.submit("users:42", Duration.ofSeconds(1), () -> {
            refreshes.incrementAndGet();
            completed.countDown();
        })).isTrue();
        assertThat(coordinator.submit("users:42", Duration.ofSeconds(1), refreshes::incrementAndGet)).isFalse();

        assertThat(completed.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(refreshes).hasValue(1);
        assertThat(coordinator.submittedCount()).isEqualTo(1);
        assertThat(coordinator.succeededCount()).isEqualTo(1);
        assertThat(coordinator.suppressedCount()).isEqualTo(1);
        executor.shutdownNow();
    }

    @Test
    void shouldTrackAsyncRefreshUntilStageCompletes() {
        var executor = Executors.newSingleThreadExecutor();
        CacheRefreshCoordinator coordinator = new CacheRefreshCoordinator((key, cooldown) -> true, executor);
        CompletableFuture<Void> operation = new CompletableFuture<>();

        assertThat(coordinator.submitAsync("users:42", Duration.ofSeconds(1), () -> operation)).isTrue();
        assertThat(coordinator.succeededCount()).isZero();

        operation.complete(null);
        org.awaitility.Awaitility.await()
            .atMost(Duration.ofSeconds(1))
            .untilAsserted(() -> assertThat(coordinator.succeededCount()).isEqualTo(1));
        executor.shutdownNow();
    }

}
