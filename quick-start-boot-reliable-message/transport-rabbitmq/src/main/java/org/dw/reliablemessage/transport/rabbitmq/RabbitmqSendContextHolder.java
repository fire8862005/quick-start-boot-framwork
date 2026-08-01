package org.dw.reliablemessage.transport.rabbitmq;

import java.util.Map;

/**
 * RabbitMQ expert API 的发送上下文。
 */
public final class RabbitmqSendContextHolder {

    private static final ThreadLocal<RabbitmqSendContext> HOLDER = new ThreadLocal<>();

    private RabbitmqSendContextHolder() {
    }

    public static void set(RabbitmqSendContext context) {
        HOLDER.set(context);
    }

    public static RabbitmqSendContext get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public record RabbitmqSendContext(Map<String, String> headers) {
    }

}
