package org.dw.reliablemessage.core.consumer;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * listener 在当前进程内的运行态账本。
 */
final class ListenerRuntimeState {

    private final String listenerId;

    private final AtomicInteger inflight = new AtomicInteger();

    private final Map<Integer, ListenerBlockedSnapshot> blockedByPartition = new ConcurrentHashMap<>();

    private volatile ListenerBlockedSnapshot lastBlocked;

    private volatile boolean paused;

    ListenerRuntimeState(String listenerId) {
        this.listenerId = listenerId;
    }

    void incrementInflight() {
        inflight.incrementAndGet();
    }

    void decrementInflight() {
        inflight.updateAndGet(current -> Math.max(0, current - 1));
    }

    void markBlocked(ListenerBlockedSnapshot snapshot) {
        blockedByPartition.put(snapshot.partition(), snapshot);
        lastBlocked = snapshot;
    }

    void retainBlockedPartitions(Set<Integer> partitions) {
        blockedByPartition.keySet().removeIf(partition -> !partitions.contains(partition));
    }

    void markPaused(boolean paused) {
        this.paused = paused;
    }

    void markStopped() {
        this.paused = false;
    }

    boolean isCurrentlyBlocked() {
        return !blockedByPartition.isEmpty();
    }

    int blockedPartitionCount() {
        return blockedByPartition.size();
    }

    ListenerRuntimeSnapshot snapshot(boolean running, boolean pausedFromHandle) {
        return new ListenerRuntimeSnapshot(listenerId, running, pausedFromHandle || paused, inflight.get(),
                isCurrentlyBlocked(), blockedPartitionCount(), lastBlocked);
    }

}
