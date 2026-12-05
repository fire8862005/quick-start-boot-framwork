package org.dw.mqtt.common.support;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Owns cancellable reconnect retries instead of relying on a transport client's hidden
 * timer.
 */
public final class MqttReconnectCoordinator implements AutoCloseable {

    private static final Logger log = Logger.getLogger(MqttReconnectCoordinator.class.getName());

    private static final long INITIAL_DELAY_MILLIS = 1000L;

    private final AtomicBoolean closed = new AtomicBoolean(false);

    private final ScheduledThreadPoolExecutor executor;

    public MqttReconnectCoordinator(String threadNamePrefix) {
        AtomicInteger threadNumber = new AtomicInteger();
        ThreadFactory threadFactory = task -> {
            Thread thread = new Thread(task, threadNamePrefix + "-" + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        executor = new ScheduledThreadPoolExecutor(2, threadFactory);
        executor.setRemoveOnCancelPolicy(true);
    }

    public Retry newRetry(String name, int maxDelayMillis, Runnable reconnect) {
        return new Retry(name, Math.max((int) INITIAL_DELAY_MILLIS, maxDelayMillis), reconnect);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            executor.shutdownNow();
        }
    }

    public final class Retry {

        private final String name;

        private final long maxDelayMillis;

        private final Runnable reconnect;

        private boolean enabled;

        private boolean running;

        private boolean retryRequestedWhileRunning;

        private long delayMillis = INITIAL_DELAY_MILLIS;

        private ScheduledFuture<?> scheduled;

        private Retry(String name, long maxDelayMillis, Runnable reconnect) {
            this.name = name;
            this.maxDelayMillis = maxDelayMillis;
            this.reconnect = reconnect;
        }

        public synchronized void enable() {
            if (!closed.get()) {
                enabled = true;
            }
        }

        public synchronized boolean isEnabled() {
            return enabled && !closed.get();
        }

        public synchronized boolean prepareConnectionAttempt(boolean automaticReconnect, boolean reconnectConfigured) {
            if (closed.get()) {
                return false;
            }
            if (automaticReconnect) {
                return enabled;
            }
            if (reconnectConfigured) {
                enabled = true;
            }
            return true;
        }

        public synchronized void pause() {
            enabled = false;
            retryRequestedWhileRunning = false;
            cancelScheduled();
        }

        public synchronized void connected() {
            delayMillis = INITIAL_DELAY_MILLIS;
            cancelScheduled();
        }

        public synchronized void schedule() {
            if (!enabled || closed.get()) {
                return;
            }
            if (running) {
                retryRequestedWhileRunning = true;
                return;
            }
            if (scheduled == null || scheduled.isDone()) {
                try {
                    scheduled = executor.schedule(this::attemptReconnect, delayMillis, TimeUnit.MILLISECONDS);
                }
                catch (RejectedExecutionException exception) {
                    if (!closed.get()) {
                        throw exception;
                    }
                }
            }
        }

        private void attemptReconnect() {
            synchronized (this) {
                scheduled = null;
                if (!enabled || closed.get()) {
                    return;
                }
                running = true;
                retryRequestedWhileRunning = false;
            }
            boolean succeeded = false;
            try {
                reconnect.run();
                succeeded = true;
            }
            catch (RuntimeException exception) {
                log.log(Level.WARNING, "MQTT 自动重连失败: clientId=" + name, exception);
            }
            finally {
                synchronized (this) {
                    running = false;
                    updateDelay(succeeded);
                    if (enabled && !closed.get() && (!succeeded || retryRequestedWhileRunning)) {
                        schedule();
                    }
                }
            }
        }

        private void updateDelay(boolean succeeded) {
            delayMillis = succeeded ? INITIAL_DELAY_MILLIS : Math.min(delayMillis * 2, maxDelayMillis);
        }

        private void cancelScheduled() {
            if (scheduled != null) {
                scheduled.cancel(false);
                scheduled = null;
            }
        }

    }

}
