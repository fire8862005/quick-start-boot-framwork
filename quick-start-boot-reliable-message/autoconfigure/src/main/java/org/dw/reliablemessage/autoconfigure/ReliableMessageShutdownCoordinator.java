package org.dw.reliablemessage.autoconfigure;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.DisposableBean;

/**
 * 可靠消息资源兜底关闭器。
 */
public class ReliableMessageShutdownCoordinator implements DisposableBean {

    private final ExecutorService[] executors;

    public ReliableMessageShutdownCoordinator(ExecutorService... executors) {
        this.executors = executors;
    }

    @Override
    public void destroy() throws Exception {
        for (ExecutorService executor : executors) {
            if (executor == null) {
                continue;
            }
            executor.shutdown();
        }
        for (ExecutorService executor : executors) {
            if (executor == null) {
                continue;
            }
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

}
