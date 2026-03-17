package org.dw.mqtt.interceptor;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.exception.MqttException;
import org.dw.mqtt.exception.MqttExceptionCategory;

/**
 * 默认限流拦截器。
 */
public class RateLimitInterceptor implements InboundInterceptor {

    private final int maxMessagesPerSecond;
    private final LongSupplier currentTimeSupplier;
    private final AtomicReference<RateLimitWindow> rateLimitWindow;

    public RateLimitInterceptor(MqttModuleProperties properties) {
        this(properties, System::currentTimeMillis);
    }

    RateLimitInterceptor(MqttModuleProperties properties, LongSupplier currentTimeSupplier) {
        this.maxMessagesPerSecond = properties.getInbound().getMaxMessagesPerSecond();
        this.currentTimeSupplier = currentTimeSupplier == null ? System::currentTimeMillis : currentTimeSupplier;
        this.rateLimitWindow = new AtomicReference<>(new RateLimitWindow(this.currentTimeSupplier.getAsLong(), 0));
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
        int messageCount = nextMessageCount(currentTimeSupplier.getAsLong());
        if (messageCount > maxMessagesPerSecond) {
            throw new MqttException("MQTT_RATE_LIMITED",
                    MqttExceptionCategory.PROTOCOL,
                    true,
                    "MQTT 入站消息超过限流阈值",
                    null,
                    Map.of("topic", envelope.topic(), "maxMessagesPerSecond", maxMessagesPerSecond));
        }
        return envelope;
    }

    private int nextMessageCount(long currentTime) {
        while (true) {
            RateLimitWindow currentWindow = rateLimitWindow.get();
            boolean expired = currentTime - currentWindow.windowStartedAt() >= 1000;
            RateLimitWindow nextWindow = expired
                    ? new RateLimitWindow(currentTime, 1)
                    : new RateLimitWindow(currentWindow.windowStartedAt(), currentWindow.messageCount() + 1);
            if (rateLimitWindow.compareAndSet(currentWindow, nextWindow)) {
                return nextWindow.messageCount();
            }
        }
    }

    /**
     * 记录当前秒窗口及其累计消息数，确保窗口切换与计数递增以原子方式完成。
     */
    private record RateLimitWindow(long windowStartedAt, int messageCount) {
    }
}
