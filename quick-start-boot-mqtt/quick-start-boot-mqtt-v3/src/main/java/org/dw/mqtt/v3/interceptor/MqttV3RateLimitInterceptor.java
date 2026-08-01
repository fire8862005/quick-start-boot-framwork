package org.dw.mqtt.v3.interceptor;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v3.api.MqttV3InboundInterceptor;
import org.dw.mqtt.v3.config.MqttV3Properties;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT V3 简单秒级限流拦截器。
 */
public class MqttV3RateLimitInterceptor implements MqttV3InboundInterceptor {

    private final MqttV3Properties properties;

    private final AtomicLong windowSecond = new AtomicLong(-1);

    private final AtomicInteger counter = new AtomicInteger();

    public MqttV3RateLimitInterceptor(MqttV3Properties properties) {
        this.properties = properties;
    }

    @Override
    public int getOrder() {
        return -10;
    }

    @Override
    public MqttV3InboundEnvelope intercept(MqttV3InboundEnvelope envelope) {
        int max = properties.getInbound().getMaxMessagesPerSecond();
        if (max <= 0) {
            return envelope;
        }
        long currentSecond = System.currentTimeMillis() / 1000;
        long previous = windowSecond.get();
        if (previous != currentSecond && windowSecond.compareAndSet(previous, currentSecond)) {
            counter.set(0);
        }
        int current = counter.incrementAndGet();
        if (current > max) {
            throw new MqttException("MQTT_V3_RATE_LIMITED", MqttExceptionCategory.PROTOCOL, true, "MQTT V3 入站消息超过限流阈值",
                    null, Map.of("topic", envelope.topic(), "maxMessagesPerSecond", max));
        }
        return envelope;
    }

}
