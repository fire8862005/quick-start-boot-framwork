package org.dw.cache.reactive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ReactiveSingleFlightTest {

    @Test
    void shouldRemainLazyAndReuseConcurrentLoad() {
        ReactiveSingleFlight singleFlight = new ReactiveSingleFlight(10, Duration.ofSeconds(2));
        AtomicInteger subscriptions = new AtomicInteger();

        Mono<String> first = singleFlight.execute("user", () -> Mono.defer(() -> {
            subscriptions.incrementAndGet();
            return Mono.delay(Duration.ofMillis(20)).thenReturn("value");
        }));

        assertThat(subscriptions).hasValue(0);
        StepVerifier.create(Mono.zip(first, singleFlight.execute("user", () -> Mono.just("other"))))
            .expectNextMatches(tuple -> tuple.getT1().equals("value") && tuple.getT2().equals("value"))
            .verifyComplete();
        assertThat(subscriptions).hasValue(1);
        assertThat(singleFlight.inflightCount()).isZero();
        assertThat(singleFlight.reusedCount()).isEqualTo(1);
        assertThat(singleFlight.timeoutCount()).isZero();
        assertThat(singleFlight.rejectedCount()).isZero();
    }

}
