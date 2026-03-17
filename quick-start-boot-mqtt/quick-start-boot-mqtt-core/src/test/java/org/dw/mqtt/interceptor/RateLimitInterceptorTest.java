package org.dw.mqtt.interceptor;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.exception.MqttException;
import org.junit.jupiter.api.Test;

class RateLimitInterceptorTest {

    @Test
    void shouldAllowOnlyThresholdMessagesWhenInvokedConcurrently() throws Exception {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setMaxMessagesPerSecond(4);
        RateLimitInterceptor interceptor = new RateLimitInterceptor(properties, () -> 10_000L);
        MqttInboundEnvelope envelope = sampleEnvelope();

        AtomicInteger passedCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CopyOnWriteArrayList<Throwable> unexpectedFailures = new CopyOnWriteArrayList<>();
        CountDownLatch ready = new CountDownLatch(12);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(12);
        try {
            for (int index = 0; index < 12; index++) {
                executorService.submit(() -> {
                    ready.countDown();
                    await(start);
                    try {
                        interceptor.intercept(envelope);
                        passedCount.incrementAndGet();
                    } catch (MqttException mqttException) {
                        if ("MQTT_RATE_LIMITED".equals(mqttException.getErrorCode())) {
                            rejectedCount.incrementAndGet();
                            return;
                        }
                        unexpectedFailures.add(mqttException);
                    } catch (Throwable throwable) {
                        unexpectedFailures.add(throwable);
                    }
                });
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
        } finally {
            executorService.shutdown();
            assertThat(executorService.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(unexpectedFailures).isEmpty();
        assertThat(passedCount.get()).isEqualTo(4);
        assertThat(rejectedCount.get()).isEqualTo(8);
    }

    @Test
    void shouldResetCounterAfterWindowMovesForward() {
        AtomicLong currentTime = new AtomicLong(1_000L);
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setMaxMessagesPerSecond(2);
        RateLimitInterceptor interceptor = new RateLimitInterceptor(properties, currentTime::get);
        MqttInboundEnvelope envelope = sampleEnvelope();

        interceptor.intercept(envelope);
        interceptor.intercept(envelope);

        MqttException limited = null;
        try {
            interceptor.intercept(envelope);
        } catch (MqttException mqttException) {
            limited = mqttException;
        }
        assertThat(limited).isNotNull();
        assertThat(limited.getErrorCode()).isEqualTo("MQTT_RATE_LIMITED");

        currentTime.addAndGet(1_001L);

        assertThat(interceptor.intercept(envelope)).isSameAs(envelope);
    }

    private static MqttInboundEnvelope sampleEnvelope() {
        return new MqttInboundEnvelope(
                "client-a",
                "device/demo/up",
                "payload".getBytes(),
                1,
                false,
                100,
                Instant.now(),
                Map.of());
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new AssertionError("等待并发测试起跑信号时被中断", interruptedException);
        }
    }
}
