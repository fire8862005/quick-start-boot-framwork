package org.dw.mqtt.benchmark.app;

import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.springframework.context.event.EventListener;

/**
 * benchmark 失败事件监听器。
 */
public class BenchmarkFailureListener {

    private final BenchmarkMetricsCollector collector;

    public BenchmarkFailureListener(BenchmarkMetricsCollector collector) {
        this.collector = collector;
    }

    @EventListener
    public void onFailure(MqttInboundFailureEvent event) {
        collector.recordError();
    }
}
