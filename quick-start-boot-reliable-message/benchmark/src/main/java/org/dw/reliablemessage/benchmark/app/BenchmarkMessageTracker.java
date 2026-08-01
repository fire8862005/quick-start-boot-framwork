package org.dw.reliablemessage.benchmark.app;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

/**
 * benchmark 消息收敛器。
 */
@Component
public class BenchmarkMessageTracker {

    private final AtomicReference<String> activeRunId = new AtomicReference<>();

    private final AtomicLong handledMessages = new AtomicLong();

    private final Queue<Long> handledLatenciesNanos = new ConcurrentLinkedQueue<>();

    public synchronized void activateRun(String runId) {
        activeRunId.set(runId);
        handledMessages.set(0L);
        handledLatenciesNanos.clear();
    }

    public synchronized void clear() {
        activeRunId.set(null);
        handledMessages.set(0L);
        handledLatenciesNanos.clear();
    }

    public void recordHandled(BenchmarkMessagePayload payload) {
        if (!Objects.equals(activeRunId.get(), payload.runId())) {
            return;
        }
        handledMessages.incrementAndGet();
        handledLatenciesNanos.add(System.nanoTime() - payload.sentAtNanos());
    }

    public long handledMessages() {
        return handledMessages.get();
    }

    public List<Long> latenciesNanos() {
        return new ArrayList<>(handledLatenciesNanos);
    }

    public boolean awaitHandled(long expectedMessages, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (handledMessages() >= expectedMessages) {
                return true;
            }
            sleepSilently(50L);
        }
        return handledMessages() >= expectedMessages;
    }

    private void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

}
