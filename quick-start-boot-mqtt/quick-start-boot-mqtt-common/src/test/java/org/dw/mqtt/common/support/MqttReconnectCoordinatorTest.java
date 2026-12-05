package org.dw.mqtt.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class MqttReconnectCoordinatorTest {

    @Test
    void shouldBackOffAfterFailureAndStopRetryingAfterSuccess() throws InterruptedException {
        AtomicInteger attempts = new AtomicInteger();
        CountDownLatch firstAttemptFailed = new CountDownLatch(1);
        CountDownLatch succeeded = new CountDownLatch(1);

        try (MqttReconnectCoordinator coordinator = new MqttReconnectCoordinator("mqtt-retry-test")) {
            MqttReconnectCoordinator.Retry retry = coordinator.newRetry("client", 2000, () -> {
                if (attempts.incrementAndGet() == 1) {
                    firstAttemptFailed.countDown();
                    throw new IllegalStateException("first attempt fails");
                }
                succeeded.countDown();
            });

            retry.enable();
            retry.schedule();

            assertThat(firstAttemptFailed.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(succeeded.await(1200, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(succeeded.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(attempts.get()).isEqualTo(2);
            assertThat(retry.isEnabled()).isTrue();
        }
    }

    @Test
    void shouldCoalesceScheduledRetriesAndHonorRetryRequestedWhileRunning() throws InterruptedException {
        AtomicInteger attempts = new AtomicInteger();
        CountDownLatch firstAttemptStarted = new CountDownLatch(1);
        CountDownLatch finishFirstAttempt = new CountDownLatch(1);
        CountDownLatch secondAttemptStarted = new CountDownLatch(1);

        try (MqttReconnectCoordinator coordinator = new MqttReconnectCoordinator("mqtt-retry-test")) {
            MqttReconnectCoordinator.Retry retry = coordinator.newRetry("client", 1000, () -> {
                int attempt = attempts.incrementAndGet();
                if (attempt == 1) {
                    firstAttemptStarted.countDown();
                    await(finishFirstAttempt);
                }
                else if (attempt == 2) {
                    secondAttemptStarted.countDown();
                }
            });

            retry.enable();
            retry.schedule();
            retry.schedule();
            retry.schedule();

            assertThat(firstAttemptStarted.await(10, TimeUnit.SECONDS)).isTrue();
            retry.schedule();
            assertThat(secondAttemptStarted.await(1200, TimeUnit.MILLISECONDS)).isFalse();
            finishFirstAttempt.countDown();

            assertThat(secondAttemptStarted.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(new CountDownLatch(1).await(1200, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(attempts.get()).isEqualTo(2);
        }
    }

    @Test
    void shouldNotInterruptScheduledAttemptBlockedOnLifecycleLock() throws InterruptedException {
        AtomicInteger attempts = new AtomicInteger();

        try (MqttReconnectCoordinator coordinator = new MqttReconnectCoordinator("mqtt-retry-lock-test")) {
            MqttReconnectCoordinator.Retry retry = coordinator.newRetry("client", 1000, attempts::incrementAndGet);
            retry.enable();

            synchronized (retry) {
                retry.schedule();
                Thread reconnectThread = awaitBlockedReconnectThread();
                retry.pause();

                assertThat(reconnectThread.isInterrupted()).isFalse();
            }

            assertThat(new CountDownLatch(1).await(200, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(attempts.get()).isZero();
        }
    }

    @Test
    void shouldNotRepeatRetryRequestedBeforePauseAfterRetryIsReenabled() throws InterruptedException {
        AtomicInteger attempts = new AtomicInteger();
        CountDownLatch firstAttemptStarted = new CountDownLatch(1);
        CountDownLatch finishFirstAttempt = new CountDownLatch(1);

        try (MqttReconnectCoordinator coordinator = new MqttReconnectCoordinator("mqtt-retry-test")) {
            MqttReconnectCoordinator.Retry retry = coordinator.newRetry("client", 1000, () -> {
                if (attempts.incrementAndGet() == 1) {
                    firstAttemptStarted.countDown();
                    await(finishFirstAttempt);
                }
            });

            retry.enable();
            retry.schedule();
            assertThat(firstAttemptStarted.await(10, TimeUnit.SECONDS)).isTrue();
            retry.schedule();
            retry.pause();
            retry.enable();
            finishFirstAttempt.countDown();

            assertThat(new CountDownLatch(1).await(1200, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(attempts.get()).isEqualTo(1);
        }
    }

    @Test
    void shouldSkipReconnectWhenClosedWhileAttemptWaitsForRetryLock() throws InterruptedException {
        AtomicInteger attempts = new AtomicInteger();

        try (MqttReconnectCoordinator coordinator = new MqttReconnectCoordinator("mqtt-retry-test")) {
            MqttReconnectCoordinator.Retry retry = coordinator.newRetry("client", 1000, attempts::incrementAndGet);
            retry.enable();

            synchronized (retry) {
                retry.schedule();
                assertThat(new CountDownLatch(1).await(1200, TimeUnit.MILLISECONDS)).isFalse();
                coordinator.close();
            }

            assertThat(new CountDownLatch(1).await(200, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(attempts.get()).isZero();
        }
    }

    @Test
    void shouldPrepareManualAndAutomaticConnectionAttempts() {
        try (MqttReconnectCoordinator coordinator = new MqttReconnectCoordinator("mqtt-retry-test")) {
            MqttReconnectCoordinator.Retry retry = coordinator.newRetry("client", 1000, () -> {
            });

            assertThat(retry.prepareConnectionAttempt(true, true)).isFalse();
            assertThat(retry.prepareConnectionAttempt(false, true)).isTrue();
            assertThat(retry.isEnabled()).isTrue();
            assertThat(retry.prepareConnectionAttempt(true, false)).isTrue();
            retry.pause();
            assertThat(retry.prepareConnectionAttempt(false, false)).isTrue();
            assertThat(retry.isEnabled()).isFalse();
            coordinator.close();
            assertThat(retry.prepareConnectionAttempt(false, true)).isFalse();
        }
    }

    @Test
    void shouldCancelScheduledRetriesWhenPausedOrClosed() throws InterruptedException {
        AtomicInteger connectedAttempts = new AtomicInteger();
        AtomicInteger pausedAttempts = new AtomicInteger();
        AtomicInteger closedAttempts = new AtomicInteger();

        try (MqttReconnectCoordinator coordinator = new MqttReconnectCoordinator("mqtt-retry-test");
                MqttReconnectCoordinator closedCoordinator = new MqttReconnectCoordinator("mqtt-retry-test-closed")) {
            MqttReconnectCoordinator.Retry connectedRetry = coordinator.newRetry("connected", 1000,
                    connectedAttempts::incrementAndGet);
            MqttReconnectCoordinator.Retry pausedRetry = coordinator.newRetry("paused", 1000,
                    pausedAttempts::incrementAndGet);
            connectedRetry.enable();
            connectedRetry.schedule();
            connectedRetry.connected();
            pausedRetry.enable();
            pausedRetry.schedule();
            pausedRetry.pause();
            pausedRetry.schedule();
            pausedRetry.enable();
            MqttReconnectCoordinator.Retry closedRetry = closedCoordinator.newRetry("closed", 1000,
                    closedAttempts::incrementAndGet);
            closedRetry.enable();
            closedRetry.schedule();
            closedCoordinator.close();
            closedCoordinator.close();
            closedRetry.enable();
            closedRetry.schedule();

            pausedRetry.enable();
            assertThat(closedRetry.isEnabled()).isFalse();
            assertThat(new CountDownLatch(1).await(1200, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(connectedAttempts.get()).isZero();
            assertThat(pausedAttempts.get()).isZero();
            assertThat(closedAttempts.get()).isZero();
        }
    }

    private static Thread awaitBlockedReconnectThread() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if (!thread.getName().startsWith("mqtt-retry-lock-test-")
                        || thread.getState() != Thread.State.BLOCKED) {
                    continue;
                }
                for (StackTraceElement frame : thread.getStackTrace()) {
                    if (frame.getMethodName().equals("attemptReconnect")) {
                        return thread;
                    }
                }
            }
            Thread.sleep(10);
        }
        throw new AssertionError("reconnect attempt did not block on its lifecycle lock");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("timed out waiting for the reconnect test gate");
            }
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

}
