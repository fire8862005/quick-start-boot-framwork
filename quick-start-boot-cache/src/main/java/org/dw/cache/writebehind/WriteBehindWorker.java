package org.dw.cache.writebehind;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.dw.cache.core.CacheClient;

public class WriteBehindWorker {
    private final LocalWriteBehindQueue queue;
    private final CacheClient delegate;
    private final int batch;

    public WriteBehindWorker(LocalWriteBehindQueue queue, CacheClient delegate, Duration interval, int batch) {
        this.queue = queue;
        this.delegate = delegate;
        this.batch = batch;
        long periodMs = Math.max(100L, interval.toMillis());
        ScheduledExecutorService ses = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "cache-write-behind");
            t.setDaemon(true);
            return t;
        });
        ses.scheduleWithFixedDelay(this::drainAndFlush, periodMs, periodMs, TimeUnit.MILLISECONDS);
    }

    private void drainAndFlush() {
        List<WriteBehindTask> tasks = queue.drain(batch);
        for (WriteBehindTask t : tasks) {
            try {
                switch (t.getOp()) {
                    case PUT ->
                            delegate.put(t.getKey(), t.getPayload(), t.getTtlMillis() == null ? null : Duration.ofMillis(t.getTtlMillis()));
                    case EVICT -> delegate.evict(t.getKey());
                }
            } catch (Exception ignored) {
                // drop or log; keep simple for Phase
            }
        }
    }
}

