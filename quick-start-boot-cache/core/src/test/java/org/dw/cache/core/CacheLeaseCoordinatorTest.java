package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.port.CacheLease;
import org.junit.jupiter.api.Test;

class CacheLeaseCoordinatorTest {

    @Test
    void shouldRenewLeaseUntilSessionCloses() throws Exception {
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        AtomicInteger renewals = new AtomicInteger();
        CacheLease lease = new CacheLease() {
            @Override
            public String resourceKey() {
                return "lease";
            }

            @Override
            public String ownerToken() {
                return "owner";
            }

            @Override
            public boolean renew(Duration leaseTime) {
                renewals.incrementAndGet();
                return true;
            }

            @Override
            public void close() {
            }
        };
        try {
            CacheLeaseCoordinator coordinator = new CacheLeaseCoordinator(scheduler);
            try (CacheLeaseCoordinator.LeaseSession session = coordinator.start(lease, Duration.ofMillis(100),
                    Duration.ofMillis(10))) {
                Thread.sleep(35);
                assertThat(session.valid()).isTrue();
            }
            assertThat(renewals.get()).isGreaterThanOrEqualTo(2);
        }
        finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void shouldCountRenewalFailures() throws Exception {
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        CacheLease lease = new CacheLease() {
            @Override
            public String resourceKey() {
                return "lease";
            }

            @Override
            public String ownerToken() {
                return "owner";
            }

            @Override
            public boolean renew(Duration leaseTime) {
                return false;
            }

            @Override
            public void close() {
            }
        };
        try {
            CacheLeaseCoordinator coordinator = new CacheLeaseCoordinator(scheduler);
            try (CacheLeaseCoordinator.LeaseSession ignored = coordinator.start(lease, Duration.ofMillis(100),
                    Duration.ofMillis(10))) {
                org.awaitility.Awaitility.await()
                    .atMost(Duration.ofSeconds(1))
                    .untilAsserted(() -> assertThat(coordinator.renewalFailureCount()).isGreaterThan(0));
            }
        }
        finally {
            scheduler.shutdownNow();
        }
    }

}
