package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class SingleFlightServiceTest {

    @Test
    void shouldReuseInFlightFutureForSameKey() {
        SingleFlightService service = new SingleFlightService();
        AtomicInteger invocationCount = new AtomicInteger();
        CompletableFuture<String> source = new CompletableFuture<>();

        CompletionStage<String> first = service.executeStage("user::1", () -> {
            invocationCount.incrementAndGet();
            return source;
        });
        CompletionStage<String> second = service.executeStage("user::1", () -> {
            invocationCount.incrementAndGet();
            return CompletableFuture.completedFuture("other");
        });

        source.complete("cached-value");

        assertThat(first.toCompletableFuture().join()).isEqualTo("cached-value");
        assertThat(second.toCompletableFuture().join()).isEqualTo("cached-value");
        assertThat(invocationCount).hasValue(1);
    }
}
