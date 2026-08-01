package org.dw.reliablemessage.transport.rocketmq;

import java.util.Map;

/**
 * RocketMQ expert API 的发送上下文。
 */
public final class RocketmqSendContextHolder {

    private static final ThreadLocal<RocketmqSendContext> HOLDER = new ThreadLocal<>();

    private RocketmqSendContextHolder() {
    }

    public static void set(RocketmqSendContext context) {
        HOLDER.set(context);
    }

    public static RocketmqSendContext get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public record RocketmqSendContext(Map<String, String> properties) {
    }

}
