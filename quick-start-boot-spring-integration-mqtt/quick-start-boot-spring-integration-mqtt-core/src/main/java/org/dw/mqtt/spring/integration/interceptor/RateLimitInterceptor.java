package org.dw.mqtt.spring.integration.interceptor;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.spi.InboundInterceptor;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.dw.mqtt.spring.integration.exception.MqttException;
import org.dw.mqtt.spring.integration.exception.MqttExceptionCategory;

/**
 * 默认限流拦截器。
 */
public class RateLimitInterceptor implements InboundInterceptor {

    private final int maxMessagesPerSecond;
    private final AtomicInteger currentCount = new AtomicInteger(0);
    private final AtomicLong lastResetTime = new AtomicLong(System.currentTimeMillis());

    public RateLimitInterceptor(SpringIntegrationMqttProperties properties) {
        this.maxMessagesPerSecond = properties.getInbound().getMaxMessagesPerSecond();
    }

    @Override
    public int getOrder() {
        return 0;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        if (maxMessagesPerSecond <= 0) {
            return envelope;
        }
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastResetTime.get() >= 1000) {
            currentCount.set(0);
            lastResetTime.set(currentTime);
        }
        if (currentCount.incrementAndGet() > maxMessagesPerSecond) {
            throw new MqttException("MQTT_RATE_LIMITED",
                    MqttExceptionCategory.PROTOCOL,
                    true,
                    "MQTT 入站消息超过限流阈值",
                    null,
                    Map.of("topic", envelope.topic(), "maxMessagesPerSecond", maxMessagesPerSecond));
        }
        return envelope;
    }
}
