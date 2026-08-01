package org.dw.mqtt.v5.interceptor;

import java.util.Map;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.common.support.MqttTopicPatternMatcher;
import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT V5 入站载荷与主题白名单校验拦截器。
 */
public class MqttV5PayloadValidationInterceptor implements MqttV5InboundInterceptor {

    private final MqttV5Properties properties;

    public MqttV5PayloadValidationInterceptor(MqttV5Properties properties) {
        this.properties = properties;
    }

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public MqttV5InboundEnvelope intercept(MqttV5InboundEnvelope envelope) {
        if (envelope.payload().length > properties.getInbound().getMaxPayloadSize()) {
            throw new MqttException("MQTT_V5_PAYLOAD_TOO_LARGE", MqttExceptionCategory.PROTOCOL, false,
                    "MQTT V5 消息载荷超过最大限制", null,
                    Map.of("topic", envelope.topic(), "payloadSize", envelope.payload().length));
        }
        if (!properties.getInbound().getAllowedTopicPatterns().isEmpty()) {
            boolean matched = properties.getInbound()
                .getAllowedTopicPatterns()
                .stream()
                .anyMatch(pattern -> MqttTopicPatternMatcher.matches(envelope.topic(), pattern));
            if (!matched) {
                throw new MqttException("MQTT_V5_TOPIC_NOT_ALLOWED", MqttExceptionCategory.PROTOCOL, false,
                        "MQTT V5 主题未通过白名单校验", null, Map.of("topic", envelope.topic()));
            }
        }
        return envelope;
    }

}
