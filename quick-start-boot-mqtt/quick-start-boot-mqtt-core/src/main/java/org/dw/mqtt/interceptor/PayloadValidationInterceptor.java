package org.dw.mqtt.interceptor;

import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.exception.ProtocolDecodeException;
import org.dw.mqtt.support.MqttTopicPatternMatcher;

/**
 * 默认载荷校验拦截器。
 */
public class PayloadValidationInterceptor implements InboundInterceptor {

    private final MqttModuleProperties properties;

    public PayloadValidationInterceptor(MqttModuleProperties properties) {
        this.properties = properties;
    }

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        if (envelope.payload().length > properties.getInbound().getMaxPayloadSize()) {
            throw new ProtocolDecodeException("MQTT 消息载荷超过最大限制",
                    null,
                    Map.of("topic", envelope.topic(), "payloadSize", envelope.payload().length));
        }
        if (!properties.getInbound().getAllowedTopicPatterns().isEmpty()) {
            boolean matched = properties.getInbound().getAllowedTopicPatterns().stream()
                    .anyMatch(pattern -> MqttTopicPatternMatcher.matches(envelope.topic(), pattern));
            if (!matched) {
                throw new ProtocolDecodeException("MQTT 主题未通过白名单校验",
                        null,
                        Map.of("topic", envelope.topic(), "allowedTopicPatterns", properties.getInbound().getAllowedTopicPatterns()));
            }
        }
        return envelope;
    }
}
