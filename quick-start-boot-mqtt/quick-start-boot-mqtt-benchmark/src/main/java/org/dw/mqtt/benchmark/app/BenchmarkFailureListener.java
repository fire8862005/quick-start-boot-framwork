package org.dw.mqtt.benchmark.app;

import org.dw.mqtt.dispatch.MqttInboundFailureEvent;
import org.springframework.context.event.EventListener;

/**
 * benchmark 失败事件监听器。
 * <p>
 * 失败事件统一记入 errorCount，方便把“发送端 publish 报错”和
 * “消费端入站处理失败”汇总到同一份 benchmark 结果里。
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
