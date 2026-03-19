package org.dw.reliablemessage.benchmark.load;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 时延统计。
 */
public record ReliableMessageLatencyMetrics(
        double meanMillis,
        double p50Millis,
        double p95Millis,
        double p99Millis,
        double maxMillis
) {

    public static ReliableMessageLatencyMetrics fromNanos(List<Long> latenciesNanos) {
        if (latenciesNanos.isEmpty()) {
            return new ReliableMessageLatencyMetrics(0D, 0D, 0D, 0D, 0D);
        }
        List<Long> sorted = new ArrayList<>(latenciesNanos);
        Collections.sort(sorted);
        double meanMillis = sorted.stream().mapToDouble(value -> value / 1_000_000D).average().orElse(0D);
        return new ReliableMessageLatencyMetrics(
                meanMillis,
                percentile(sorted, 0.50D),
                percentile(sorted, 0.95D),
                percentile(sorted, 0.99D),
                sorted.get(sorted.size() - 1) / 1_000_000D
        );
    }

    private static double percentile(List<Long> sortedLatencies, double percentile) {
        int index = (int) Math.ceil(sortedLatencies.size() * percentile) - 1;
        int safeIndex = Math.max(0, Math.min(index, sortedLatencies.size() - 1));
        return sortedLatencies.get(safeIndex) / 1_000_000D;
    }
}
