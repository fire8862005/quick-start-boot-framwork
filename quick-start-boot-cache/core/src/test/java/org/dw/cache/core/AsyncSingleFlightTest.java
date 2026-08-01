package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

class AsyncSingleFlightTest {

    @Test
    void shouldExposeReuseAndCapacityMetrics() {
        AsyncSingleFlight singleFlight = new AsyncSingleFlight(1, Duration.ofSeconds(1));
        CompletableFuture<String> leader = new CompletableFuture<>();

        var first = singleFlight.execute("users:42", () -> leader);
        var follower = singleFlight.execute("users:42", () -> CompletableFuture.completedFuture("other"));
        var rejected = singleFlight.execute("users:43", () -> CompletableFuture.completedFuture("other"));
        leader.complete("value");

        assertThat(first.toCompletableFuture().join()).isEqualTo("value");
        assertThat(follower.toCompletableFuture().join()).isEqualTo("value");
        assertThat(rejected.toCompletableFuture()).isCompletedExceptionally();
        assertThat(singleFlight.reusedCount()).isEqualTo(1);
        assertThat(singleFlight.rejectedCount()).isEqualTo(1);
        assertThat(singleFlight.timeoutCount()).isZero();
    }

}
