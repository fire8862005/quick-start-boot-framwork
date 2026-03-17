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
 * <p>
 * 这里按“整个应用实例的入站总量”做秒级窗口限流，
 * 不区分 topic 或 clientId，目标是提供一个足够轻量的全局保护阀。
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
        // 放在最后执行，让日志、载荷校验先完成，再做总量保护。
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
                // 通过 CAS 完成“窗口切换 + 计数递增”，避免并发下丢计数或重复开窗口。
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
