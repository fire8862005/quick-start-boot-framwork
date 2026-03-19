package org.dw.reliablemessage.autoconfigure;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.DisposableBean;

/**
 * 可靠消息资源兜底关闭器。
 */
public class ReliableMessageShutdownCoordinator implements DisposableBean {

    private final ExecutorService businessExecutor;
    private final ScheduledExecutorService compensationScheduler;

    public ReliableMessageShutdownCoordinator(ExecutorService businessExecutor,
                                              ScheduledExecutorService compensationScheduler) {
        this.businessExecutor = businessExecutor;
        this.compensationScheduler = compensationScheduler;
    }

    @Override
    public void destroy() throws Exception {
        businessExecutor.shutdown();
        compensationScheduler.shutdown();
        businessExecutor.awaitTermination(10, TimeUnit.SECONDS);
        compensationScheduler.awaitTermination(10, TimeUnit.SECONDS);
    }
}
