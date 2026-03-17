package org.dw.mqtt.benchmark.app;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;

/**
 * benchmark 入站消息处理器。
 */
public class BenchmarkMessageHandler implements ProtocolMessageHandler<BenchmarkInboundMessage> {

    private final BenchmarkMetricsCollector collector;

    public BenchmarkMessageHandler(BenchmarkMetricsCollector collector) {
        this.collector = collector;
    }

    @Override
    public Class<BenchmarkInboundMessage> payloadType() {
        return BenchmarkInboundMessage.class;
    }

    @Override
    public void handle(BenchmarkInboundMessage payload, MqttInboundEnvelope envelope) {
        collector.recordHandled(payload.sentAtNanos());
    }
}
