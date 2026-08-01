package org.dw.cache.core;

import java.time.Duration;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;

import org.dw.cache.api.port.CacheLease;

/**
 * 同步租约续期协调器。
 */
public final class CacheLeaseCoordinator {

    private final ScheduledExecutorService scheduler;

    private final LongAdder renewalFailures = new LongAdder();

    public CacheLeaseCoordinator(ScheduledExecutorService scheduler) {
        this.scheduler = scheduler;
    }

    public LeaseSession start(CacheLease lease, Duration leaseTime, Duration renewInterval) {
        AtomicBoolean valid = new AtomicBoolean(true);
        ScheduledFuture<?> renewal = scheduler.scheduleAtFixedRate(() -> {
            try {
                if (!lease.renew(leaseTime)) {
                    valid.set(false);
                    renewalFailures.increment();
                }
            }
            catch (RuntimeException failure) {
                valid.set(false);
                renewalFailures.increment();
            }
        }, renewInterval.toMillis(), renewInterval.toMillis(), TimeUnit.MILLISECONDS);
        return new LeaseSession(lease, renewal, valid);
    }

    public long renewalFailureCount() {
        return renewalFailures.sum();
    }

    public static final class LeaseSession implements AutoCloseable {

        private final CacheLease lease;

        private final ScheduledFuture<?> renewal;

        private final AtomicBoolean valid;

        private final AtomicBoolean closed = new AtomicBoolean();

        private LeaseSession(CacheLease lease, ScheduledFuture<?> renewal, AtomicBoolean valid) {
            this.lease = lease;
            this.renewal = renewal;
            this.valid = valid;
        }

        public boolean valid() {
            return valid.get();
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true))
                return;
            renewal.cancel(false);
            lease.close();
        }

    }

}
