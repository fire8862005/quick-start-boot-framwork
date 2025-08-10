package org.dw.cache.refresh;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public class BackgroundRefreshExecutor {
    private final ExecutorService executorService;

    public BackgroundRefreshExecutor(int threads) {
        this.executorService = Executors.newFixedThreadPool(Math.max(1, threads), new ThreadFactory() {
            private int idx = 0;

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "cache-bg-refresh-" + (++idx));
                t.setDaemon(true);
                return t;
            }
        });
    }

    public void submit(Runnable task) {
        executorService.submit(task);
    }
}

