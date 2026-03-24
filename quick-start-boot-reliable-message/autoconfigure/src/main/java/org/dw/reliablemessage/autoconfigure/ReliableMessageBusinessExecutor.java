package org.dw.reliablemessage.autoconfigure;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * reliable-message 默认业务线程池。
 * <p>
 * 这里显式使用有界队列，避免默认无界队列在积压场景下静默放大内存风险。
 */
public class ReliableMessageBusinessExecutor extends ThreadPoolExecutor {

    private final AtomicLong rejectedCount = new AtomicLong();

    public ReliableMessageBusinessExecutor(int threadCount,
                                           int queueCapacity,
                                           java.util.concurrent.ThreadFactory threadFactory) {
        super(
                threadCount,
                threadCount,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(Math.max(1, queueCapacity)),
                threadFactory
        );
        setRejectedExecutionHandler((runnable, executor) -> {
            rejectedCount.incrementAndGet();
            throw new java.util.concurrent.RejectedExecutionException("reliable-message-business-executor queue is full");
        });
    }

    public long getRejectedCount() {
        return rejectedCount.get();
    }

    public int getQueueSize() {
        return getQueue().size();
    }
}
