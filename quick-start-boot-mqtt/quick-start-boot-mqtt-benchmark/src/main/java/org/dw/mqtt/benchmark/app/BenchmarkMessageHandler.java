package org.dw.mqtt.benchmark.app;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.ProtocolMessageHandler;

/**
 * benchmark 入站消息处理器。
 * <p>
 * 这里刻意不做任何业务 IO，只记录“收到并处理完成”的时间点，
 * 目的是让 benchmark 结果尽量聚焦在框架链路本身。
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
        // 端到端时延定义为：publisher 写入发送时间戳，到处理器完成 handle 为止。
        collector.recordHandled(payload.sentAtNanos());
    }
}
