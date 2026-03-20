package org.dw.reliablemessage.transport.kafka;

import java.util.Map;

/**
 * Kafka 发送上下文持有器。
 * <p>
 * Kafka expert API 需要传递少量 provider-specific 路由信息，例如显式 partition，
 * 但我们不希望把这些字段扩散到统一主路径配置和公共发送接口里。
 * 因此这里使用线程上下文把这类信息在 expert API -> sender 之间做短生命周期透传。
 */
final class KafkaSendContextHolder {

    private static final ThreadLocal<KafkaSendContext> HOLDER = new ThreadLocal<>();

    private KafkaSendContextHolder() {
    }

    static KafkaSendContext get() {
        return HOLDER.get();
    }

    static void set(KafkaSendContext context) {
        HOLDER.set(context);
    }

    static void clear() {
        HOLDER.remove();
    }

    record KafkaSendContext(Integer partition, Map<String, String> headers) {
    }
}
