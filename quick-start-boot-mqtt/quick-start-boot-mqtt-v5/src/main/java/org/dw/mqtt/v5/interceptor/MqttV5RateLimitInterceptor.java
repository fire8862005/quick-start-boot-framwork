package org.dw.mqtt.v5.interceptor;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;

/**
 * MQTT V5 简单秒级限流拦截器。
 */
public class MqttV5RateLimitInterceptor implements MqttV5InboundInterceptor {

    private final MqttV5Properties properties;

    private final AtomicLong windowSecond = new AtomicLong(-1);

    private final AtomicInteger counter = new AtomicInteger();

    public MqttV5RateLimitInterceptor(MqttV5Properties properties) {
        this.properties = properties;
    }

    @Override
    public int getOrder() {
        return -10;
    }

    @Override
    public MqttV5InboundEnvelope intercept(MqttV5InboundEnvelope envelope) {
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
            throw new MqttException("MQTT_V5_RATE_LIMITED", MqttExceptionCategory.PROTOCOL, true, "MQTT V5 入站消息超过限流阈值",
                    null, Map.of("topic", envelope.topic(), "maxMessagesPerSecond", max));
        }
        return envelope;
    }

}
