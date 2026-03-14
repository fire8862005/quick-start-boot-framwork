package org.dw.netty.benchmark.load;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;

/**
 * 进程资源采样器。
 * <p>
 * 在压测采样期间按固定间隔采集 CPU 与线程数，并统计 GC 变化量。
 */
public class SystemResourceSampler implements AutoCloseable {

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
    private final com.sun.management.OperatingSystemMXBean operatingSystemMXBean =
            (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    private final List<GarbageCollectorMXBean> garbageCollectorMXBeans = ManagementFactory.getGarbageCollectorMXBeans();
    private final DoubleAdder cpuLoadSum = new DoubleAdder();
    private final DoubleAdder threadCountSum = new DoubleAdder();
    private final LongAdder sampleCount = new LongAdder();
    private long gcCountBefore;
    private long gcTimeBefore;

    /**
     * 开始采样。
     */
    public void start() {
        gcCountBefore = currentGcCount();
        gcTimeBefore = currentGcTime();
        scheduler.scheduleAtFixedRate(this::sample, 0, 1, TimeUnit.SECONDS);
    }

    /**
     * 结束采样并返回摘要。
     */
    public ResourceSnapshot stop() {
        scheduler.shutdownNow();
        return new ResourceSnapshot(
                sampleCount.longValue() == 0 ? 0 : cpuLoadSum.doubleValue() / sampleCount.doubleValue(),
                sampleCount.longValue() == 0 ? 0 : threadCountSum.doubleValue() / sampleCount.doubleValue(),
                currentGcCount() - gcCountBefore,
                currentGcTime() - gcTimeBefore);
    }

    private void sample() {
        double cpuLoad = operatingSystemMXBean.getProcessCpuLoad();
        if (cpuLoad >= 0) {
            cpuLoadSum.add(cpuLoad);
        }
        threadCountSum.add(threadMXBean.getThreadCount());
        sampleCount.increment();
    }

    private long currentGcCount() {
        return garbageCollectorMXBeans.stream()
                .mapToLong(bean -> Math.max(bean.getCollectionCount(), 0))
                .sum();
    }

    private long currentGcTime() {
        return garbageCollectorMXBeans.stream()
                .mapToLong(bean -> Math.max(bean.getCollectionTime(), 0))
                .sum();
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }

    /**
     * 资源采样摘要。
     */
    public record ResourceSnapshot(
            double averageCpuLoad,
            double averageThreadCount,
            long gcCountDelta,
            long gcTimeMillisDelta) {
    }
}
