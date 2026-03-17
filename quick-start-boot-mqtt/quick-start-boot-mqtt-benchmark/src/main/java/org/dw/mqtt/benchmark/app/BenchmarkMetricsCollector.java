package org.dw.mqtt.benchmark.app;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

import org.dw.mqtt.benchmark.load.MqttLatencyMetrics;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.ValueAtPercentile;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * benchmark 运行时指标采集器。
 * <p>
 * 这里使用轻量级 `SimpleMeterRegistry`，避免为了压测统计再引入额外的监控基础设施。
 */
public class BenchmarkMetricsCollector {

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final Timer endToEndTimer = Timer.builder("mqtt.benchmark.endtoend")
            .description("MQTT benchmark 端到端处理时延")
            .publishPercentiles(0.5, 0.95, 0.99)
            .register(meterRegistry);
    private final LongAdder handledMessages = new LongAdder();
    private final LongAdder errorCount = new LongAdder();

    /**
     * 记录一条处理完成的入站消息。
     */
    public void recordHandled(long sentAtNanos) {
        long latencyNanos = Math.max(0L, System.nanoTime() - sentAtNanos);
        handledMessages.increment();
        endToEndTimer.record(Duration.ofNanos(latencyNanos));
    }

    /**
     * 记录一条失败消息。
     */
    public void recordError() {
        errorCount.increment();
    }

    public long handledMessages() {
        return handledMessages.longValue();
    }

    public long errorCount() {
        return errorCount.longValue();
    }

    /**
     * 等待处理数量达到预期值，避免采样结束时仍有尾部消息未完成。
     */
    public boolean awaitHandledAtLeast(long expectedCount, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (handledMessages() >= expectedCount) {
                return true;
            }
            try {
                Thread.sleep(50L);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return handledMessages() >= expectedCount;
    }

    public MqttLatencyMetrics latencyMetrics() {
        if (endToEndTimer.count() == 0) {
            return MqttLatencyMetrics.empty();
        }
        // Micrometer 的 percentile 快照是采样窗口内的聚合值，
        // 这里统一转成毫秒，方便和 markdown/json 报告直接对齐。
        ValueAtPercentile[] percentileValues = endToEndTimer.takeSnapshot().percentileValues();
        return new MqttLatencyMetrics(
                endToEndTimer.count(),
                endToEndTimer.mean(TimeUnit.MILLISECONDS),
                endToEndTimer.max(TimeUnit.MILLISECONDS),
                percentileMillis(percentileValues, 0.5),
                percentileMillis(percentileValues, 0.95),
                percentileMillis(percentileValues, 0.99));
    }

    private double percentileMillis(ValueAtPercentile[] percentileValues, double percentile) {
        for (ValueAtPercentile percentileValue : percentileValues) {
            if (Double.compare(percentileValue.percentile(), percentile) == 0) {
                return percentileValue.value(TimeUnit.MILLISECONDS);
            }
        }
        return 0;
    }
}
