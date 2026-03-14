package org.dw.netty.benchmark.load;

import java.util.Arrays;

import org.dw.netty.benchmark.BenchmarkStageMetrics;
import org.springframework.lang.Nullable;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.ValueAtPercentile;

/**
 * Micrometer benchmark 指标快照读取器。
 */
public final class MetricSnapshotReader {

    private MetricSnapshotReader() {
    }

    public static BenchmarkStageMetrics timer(MeterRegistry meterRegistry,
                                              String name,
                                              String protocol,
                                              @Nullable String messageType) {
        Timer timer = messageType == null
                ? meterRegistry.find(name).tag("protocol", protocol).timer()
                : meterRegistry.find(name).tag("protocol", protocol).tag("messageType", messageType).timer();
        if (timer == null || timer.count() == 0) {
            return BenchmarkStageMetrics.empty();
        }
        ValueAtPercentile[] percentileValues = timer.takeSnapshot().percentileValues();
        return new BenchmarkStageMetrics(
                timer.count(),
                timer.mean(java.util.concurrent.TimeUnit.MILLISECONDS),
                timer.max(java.util.concurrent.TimeUnit.MILLISECONDS),
                percentileMillis(percentileValues, 0.5),
                percentileMillis(percentileValues, 0.95),
                percentileMillis(percentileValues, 0.99));
    }

    public static double counter(MeterRegistry meterRegistry, String name) {
        Counter counter = meterRegistry.find(name).counter();
        return counter == null ? 0 : counter.count();
    }

    public static double gauge(MeterRegistry meterRegistry, String name) {
        Gauge gauge = meterRegistry.find(name).gauge();
        return gauge == null ? 0 : gauge.value();
    }

    private static double percentileMillis(ValueAtPercentile[] percentileValues, double percentile) {
        return Arrays.stream(percentileValues)
                .filter(valueAtPercentile -> Double.compare(valueAtPercentile.percentile(), percentile) == 0)
                .map(ValueAtPercentile::value)
                .findFirst()
                .orElse(0d) / 1_000_000d;
    }
}
