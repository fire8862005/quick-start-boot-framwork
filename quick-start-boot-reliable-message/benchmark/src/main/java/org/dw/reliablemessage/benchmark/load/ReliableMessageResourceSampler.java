package org.dw.reliablemessage.benchmark.load;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * benchmark 资源采样器。
 */
public class ReliableMessageResourceSampler implements AutoCloseable {

    private final ScheduledExecutorService scheduledExecutorService = Executors
        .newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "reliable-message-benchmark-resource");
            thread.setDaemon(true);
            return thread;
        });

    private final Queue<Double> cpuLoads = new ConcurrentLinkedQueue<>();

    private final Queue<Integer> threadCounts = new ConcurrentLinkedQueue<>();

    private volatile ScheduledFuture<?> scheduledFuture;

    public void start() {
        if (scheduledFuture != null) {
            return;
        }
        scheduledFuture = scheduledExecutorService.scheduleAtFixedRate(this::capture, 0L, 500L, TimeUnit.MILLISECONDS);
    }

    public ReliableMessageResourceMetrics stopAndSnapshot() {
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
            scheduledFuture = null;
        }
        return new ReliableMessageResourceMetrics(averageCpuLoad(), averageThreadCount());
    }

    private void capture() {
        ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
        threadCounts.add(threadMXBean.getThreadCount());
        java.lang.management.OperatingSystemMXBean operatingSystemMXBean = ManagementFactory.getOperatingSystemMXBean();
        if (operatingSystemMXBean instanceof com.sun.management.OperatingSystemMXBean sunOperatingSystemMXBean) {
            double processCpuLoad = sunOperatingSystemMXBean.getProcessCpuLoad();
            if (processCpuLoad >= 0D) {
                cpuLoads.add(processCpuLoad * 100D);
            }
        }
    }

    private double averageCpuLoad() {
        return cpuLoads.stream().mapToDouble(Double::doubleValue).average().orElse(0D);
    }

    private double averageThreadCount() {
        return threadCounts.stream().mapToInt(Integer::intValue).average().orElse(0D);
    }

    @Override
    public void close() {
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
            scheduledFuture = null;
        }
        scheduledExecutorService.shutdownNow();
    }

}
