package org.dw.mqtt.benchmark.load;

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
 * benchmark 进程资源采样器。
 * <p>
 * 首版只采样当前 Java 进程的平均 CPU、线程数和 GC 增量，
 * 不去采集 broker 容器内部指标，避免把 benchmark 范围扩大成“broker 基线能力测试”。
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

    public void start() {
        gcCountBefore = currentGcCount();
        gcTimeBefore = currentGcTime();
        scheduler.scheduleAtFixedRate(this::sample, 0, 1, TimeUnit.SECONDS);
    }

    /**
     * 停止采样并返回平均值快照，而不是峰值。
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
     * 资源采样结果。
     */
    public record ResourceSnapshot(
            double averageCpuLoad,
            double averageThreadCount,
            long gcCountDelta,
            long gcTimeMillisDelta) {
    }
}
