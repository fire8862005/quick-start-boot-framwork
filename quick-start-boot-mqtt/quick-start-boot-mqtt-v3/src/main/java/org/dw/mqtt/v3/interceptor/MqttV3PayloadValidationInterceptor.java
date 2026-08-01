package org.dw.mqtt.v3.interceptor;

import java.util.Map;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.common.support.MqttTopicPatternMatcher;
import org.dw.mqtt.v3.api.MqttV3InboundInterceptor;
import org.dw.mqtt.v3.config.MqttV3Properties;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT V3 入站载荷与主题白名单校验拦截器。
 */
public class MqttV3PayloadValidationInterceptor implements MqttV3InboundInterceptor {

    private final MqttV3Properties properties;

    public MqttV3PayloadValidationInterceptor(MqttV3Properties properties) {
        this.properties = properties;
    }

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public MqttV3InboundEnvelope intercept(MqttV3InboundEnvelope envelope) {
        if (envelope.payload().length > properties.getInbound().getMaxPayloadSize()) {
            throw new MqttException("MQTT_V3_PAYLOAD_TOO_LARGE", MqttExceptionCategory.PROTOCOL, false,
                    "MQTT V3 消息载荷超过最大限制", null,
                    Map.of("topic", envelope.topic(), "payloadSize", envelope.payload().length));
        }
        if (!properties.getInbound().getAllowedTopicPatterns().isEmpty()) {
            boolean matched = properties.getInbound()
                .getAllowedTopicPatterns()
                .stream()
                .anyMatch(pattern -> MqttTopicPatternMatcher.matches(envelope.topic(), pattern));
            if (!matched) {
                throw new MqttException("MQTT_V3_TOPIC_NOT_ALLOWED", MqttExceptionCategory.PROTOCOL, false,
                        "MQTT V3 主题未通过白名单校验", null, Map.of("topic", envelope.topic()));
            }
        }
        return envelope;
    }

}
