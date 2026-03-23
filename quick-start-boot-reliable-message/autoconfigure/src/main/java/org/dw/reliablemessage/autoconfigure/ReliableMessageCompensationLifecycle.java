package org.dw.reliablemessage.autoconfigure;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.dw.reliablemessage.core.compensation.ReliableMessageCompensationService;
import org.springframework.context.SmartLifecycle;

/**
 * 补偿任务生命周期。
 */
public class ReliableMessageCompensationLifecycle implements SmartLifecycle {

    private final ReliableMessageCompensationService compensationService;
    private final ScheduledExecutorService scheduledExecutorService;
    private final ReliableMessageProperties properties;
    private volatile boolean running;
    private volatile ScheduledFuture<?> scheduledFuture;
    private volatile Throwable lastFailure;

    public ReliableMessageCompensationLifecycle(ReliableMessageCompensationService compensationService,
                                                ScheduledExecutorService scheduledExecutorService,
                                                ReliableMessageProperties properties) {
        this.compensationService = compensationService;
        this.scheduledExecutorService = scheduledExecutorService;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        if (running || !properties.getCompensation().isEnabled()) {
            return;
        }
        long interval = properties.getCompensation().getScanInterval().toMillis();
        this.scheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(
                this::safeScanAndCompensate,
                interval,
                interval,
                TimeUnit.MILLISECONDS
        );
        lastFailure = null;
        running = true;
    }

    @Override
    public synchronized void stop() {
        if (!running) {
            return;
        }
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
            scheduledFuture = null;
        }
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running
                && scheduledFuture != null
                && !scheduledFuture.isCancelled()
                && !scheduledFuture.isDone();
    }

    @Override
    public boolean isAutoStartup() {
        return properties.getCompensation().isEnabled();
    }

    @Override
    public int getPhase() {
        return 3000;
    }

    public Throwable getLastFailure() {
        return lastFailure;
    }

    private void safeScanAndCompensate() {
        try {
            compensationService.scanAndCompensate();
            lastFailure = null;
        } catch (Throwable throwable) {
            lastFailure = throwable;
        }
    }
}
