package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class SyncSingleFlightTest {

    @Test
    void shouldReuseLeaderResultAndCleanInflightEntry() throws Exception {
        SyncSingleFlight singleFlight = new SyncSingleFlight(10, Duration.ofSeconds(2));
        AtomicInteger loads = new AtomicInteger();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> singleFlight.execute("user", () -> {
                loads.incrementAndGet();
                entered.countDown();
                release.await();
                return "value";
            }));
            assertThat(entered.await(1, TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> singleFlight.execute("user", () -> "other"));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            while (singleFlight.reusedCount() == 0 && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }
            release.countDown();

            assertThat(first.get()).isEqualTo("value");
            assertThat(second.get()).isEqualTo("value");
            assertThat(loads).hasValue(1);
            assertThat(singleFlight.inflightCount()).isZero();
        }
        finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRejectWhenCapacityIsExhausted() throws Exception {
        SyncSingleFlight singleFlight = new SyncSingleFlight(1, Duration.ofSeconds(2));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        var executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> singleFlight.execute("first", () -> {
                entered.countDown();
                release.await();
                return "value";
            }));
            assertThat(entered.await(1, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> singleFlight.execute("second", () -> "value"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("容量");
        }
        finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

}
