package org.dw.mqtt.interceptor;

import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.exception.ProtocolDecodeException;
import org.dw.mqtt.support.MqttTopicPatternMatcher;

/**
 * 默认载荷校验拦截器。
 * <p>
 * 负责做两类最基础的协议前置保护：
 * - payload 大小限制
 * - topic 白名单限制
 */
public class PayloadValidationInterceptor implements InboundInterceptor {

    private final MqttModuleProperties properties;

    public PayloadValidationInterceptor(MqttModuleProperties properties) {
        this.properties = properties;
    }

    @Override
    public int getOrder() {
        // 在日志之后、限流之前执行，优先拦掉明显非法的消息。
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
                // 白名单为空表示不限制；一旦配置了白名单，就必须至少匹配一条规则才能继续分发。
                throw new ProtocolDecodeException("MQTT 主题未通过白名单校验",
                        null,
                        Map.of("topic", envelope.topic(), "allowedTopicPatterns", properties.getInbound().getAllowedTopicPatterns()));
            }
        }
        return envelope;
    }
}
