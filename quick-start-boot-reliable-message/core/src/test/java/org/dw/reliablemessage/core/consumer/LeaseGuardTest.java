package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class LeaseGuardTest {

    @Test
    void shouldRemainActiveWhenRenewalSucceeds() throws Exception {
        CountDownLatch renewed = new CountDownLatch(1);

        try (LeaseGuard guard = LeaseGuard.start(() -> {
            renewed.countDown();
            return true;
        }, Duration.ofMillis(300), "lease-renew-success", "lease lost")) {
            assertThat(renewed.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(guard.isActive()).isTrue();
            guard.assertActive();
        }
    }

    @Test
    void shouldBecomeInactiveWhenRenewalReturnsFalse() throws Exception {
        CountDownLatch renewed = new CountDownLatch(1);

        try (LeaseGuard guard = LeaseGuard.start(() -> {
            renewed.countDown();
            return false;
        }, Duration.ofMillis(300), "lease-renew-false", "lease lost")) {
            assertThat(renewed.await(2, TimeUnit.SECONDS)).isTrue();
            awaitInactive(guard);
            assertThatThrownBy(guard::assertActive).isInstanceOf(LeaseLostException.class).hasMessage("lease lost");
        }
    }

    @Test
    void shouldBecomeInactiveWhenRenewalThrows() throws Exception {
        CountDownLatch renewed = new CountDownLatch(1);

        try (LeaseGuard guard = LeaseGuard.start(() -> {
            renewed.countDown();
            throw new IllegalStateException("renew down");
        }, Duration.ofMillis(300), "lease-renew-error", "lease lost")) {
            assertThat(renewed.await(2, TimeUnit.SECONDS)).isTrue();
            awaitInactive(guard);
            assertThat(guard.isActive()).isFalse();
        }
    }

    @Test
    void shouldCancelPendingRenewalWhenClosed() throws Exception {
        AtomicInteger renewalCount = new AtomicInteger();
        LeaseGuard guard = LeaseGuard.start(() -> {
            renewalCount.incrementAndGet();
            return true;
        }, Duration.ofMillis(300), "lease-renew-close", "lease lost");

        guard.close();
        Thread.sleep(250L);

        assertThat(renewalCount).hasValue(0);
    }

    private void awaitInactive(LeaseGuard guard) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        while (guard.isActive() && System.nanoTime() < deadline) {
            Thread.sleep(10L);
        }
        assertThat(guard.isActive()).isFalse();
    }

}
