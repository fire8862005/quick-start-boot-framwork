package org.dw.reliablemessage.transport.pulsar;

import java.util.Map;

/**
 * Pulsar 发送上下文持有器。
 * <p>
 * expert API 需要透传少量 Pulsar provider-specific 信息，例如单条消息 properties，
 * 但不希望把这些字段扩散到统一主路径接口，因此这里使用线程上下文短生命周期传递。
 */
final class PulsarSendContextHolder {

    private static final ThreadLocal<PulsarSendContext> HOLDER = new ThreadLocal<>();

    private PulsarSendContextHolder() {
    }

    static PulsarSendContext get() {
        return HOLDER.get();
    }

    static void set(PulsarSendContext context) {
        HOLDER.set(context);
    }

    static void clear() {
        HOLDER.remove();
    }

    record PulsarSendContext(Map<String, String> properties) {
    }

}
