package org.dw.mqtt.benchmark.app;

import java.util.List;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.ProtocolSendRequest;
import org.dw.mqtt.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.benchmark.support.BenchmarkPayloadCodec;

/**
 * benchmark 入站协议适配器。
 * <p>
 * 首版 benchmark 只关心“消息能否从 MQTT 入站链路顺利解码并进入处理器”，
 * 因此协议对象只保留发送时间戳和消息体大小两个字段。
 */
public class BenchmarkProtocolAdapter implements BusinessProtocolAdapter<BenchmarkInboundMessage> {

    public static final String INBOUND_TOPIC_PATTERN = "benchmark/+/up";

    @Override
    public String protocolId() {
        return "mqtt-benchmark-inbound";
    }

    @Override
    public Class<BenchmarkInboundMessage> payloadType() {
        return BenchmarkInboundMessage.class;
    }

    @Override
    public List<String> inboundTopicPatterns() {
        return List.of(INBOUND_TOPIC_PATTERN);
    }

    @Override
    public boolean supports(MqttInboundEnvelope envelope) {
        return envelope.topic().startsWith("benchmark/") && envelope.topic().endsWith("/up");
    }

    @Override
    public BenchmarkInboundMessage decode(MqttInboundEnvelope envelope) {
        return BenchmarkPayloadCodec.decode(envelope.payload());
    }

    @Override
    public MqttOutboundEnvelope encode(ProtocolSendRequest<BenchmarkInboundMessage> request) {
        // 首版只测入站单向上报，不走统一协议出站；
        // 这里返回占位对象只是为了满足接口契约，正常 benchmark 流程不会调用到它。
        return MqttOutboundEnvelope.of("benchmark/unused", new byte[0], 0, false);
    }
}
