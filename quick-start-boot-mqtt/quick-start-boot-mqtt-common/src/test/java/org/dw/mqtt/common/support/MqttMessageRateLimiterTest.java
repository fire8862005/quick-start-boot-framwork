package org.dw.mqtt.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class MqttMessageRateLimiterTest {

    @Test
    void shouldEnforceLimitAndResetAtNextSecond() {
        AtomicLong clock = new AtomicLong();
        var limiter = new MqttMessageRateLimiter(clock::get);
        assertThat(limiter.tryAcquire(2)).isTrue();
        assertThat(limiter.tryAcquire(2)).isTrue();
        assertThat(limiter.tryAcquire(2)).isFalse();
        clock.set(999_999_999);
        assertThat(limiter.tryAcquire(2)).isFalse();
        clock.set(1_000_000_000);
        assertThat(limiter.tryAcquire(2)).isTrue();
    }

    @Test
    void shouldAllowUnlimitedMessagesWhenDisabled() {
        var limiter = new MqttMessageRateLimiter(() -> 0);
        assertThat(limiter.tryAcquire(0)).isTrue();
        assertThat(limiter.tryAcquire(-1)).isTrue();
    }

    @Test
    void shouldCountEveryConcurrentMessageAfterWindowChanges() throws Exception {
        AtomicLong clock = new AtomicLong(-1_000_000_000);
        var limiter = new MqttMessageRateLimiter(clock::get);
        assertThat(limiter.tryAcquire(7)).isTrue();
        var executor = Executors.newFixedThreadPool(8);
        try {
            for (int second = 0; second < 20; second++) {
                clock.set(second * 1_000_000_000L);
                AtomicInteger accepted = new AtomicInteger();
                var tasks = IntStream.range(0, 64).<java.util.concurrent.Callable<Void>>mapToObj(ignored -> () -> {
                    if (limiter.tryAcquire(7)) {
                        accepted.incrementAndGet();
                    }
                    return null;
                }).toList();
                for (var future : executor.invokeAll(tasks)) {
                    future.get();
                }
                assertThat(accepted.get()).isEqualTo(7);
            }
        }
        finally {
            executor.shutdownNow();
        }
    }

}
