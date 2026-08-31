package org.dw.reliablemessage.core.consumer;

/**
 * listener 当前运行态快照。
 */
public record ListenerRuntimeSnapshot(String listenerId, boolean running, boolean paused, int inflight, boolean blocked,
        int blockedPartitionCount, ListenerBlockedSnapshot lastBlocked) {
}
