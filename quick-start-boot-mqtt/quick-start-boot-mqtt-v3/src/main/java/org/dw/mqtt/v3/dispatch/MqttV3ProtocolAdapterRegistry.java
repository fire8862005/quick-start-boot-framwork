package org.dw.mqtt.v3.dispatch;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.dw.mqtt.common.exception.MqttConfigurationException;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttExceptionCategory;
import org.dw.mqtt.common.support.MqttTopicPatternMatcher;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;

/**
 * MQTT V3 协议适配器注册表。
 */
public class MqttV3ProtocolAdapterRegistry {

    private final Map<String, MqttV3BusinessProtocolAdapter<?>> adaptersById;

    public MqttV3ProtocolAdapterRegistry(Collection<MqttV3BusinessProtocolAdapter<?>> adapters) {
        Map<String, MqttV3BusinessProtocolAdapter<?>> tmp = new LinkedHashMap<>();
        for (MqttV3BusinessProtocolAdapter<?> adapter : adapters) {
            MqttV3BusinessProtocolAdapter<?> existing = tmp.putIfAbsent(adapter.protocolId(), adapter);
            if (existing != null && existing != adapter) {
                throw new MqttConfigurationException("检测到重复的 MQTT V3 协议标识: " + adapter.protocolId(), null,
                        Map.of("protocolId", adapter.protocolId(), "existing", existing.getClass().getName(),
                                "incoming", adapter.getClass().getName()));
            }
            for (String pattern : adapter.inboundTopicPatterns()) {
                if (pattern != null && !pattern.isBlank() && !MqttTopicPatternMatcher.isValidPattern(pattern)) {
                    throw new MqttConfigurationException("MQTT V3 入站主题模式非法: " + pattern, null,
                            Map.of("protocolId", adapter.protocolId(), "pattern", pattern));
                }
            }
        }
        this.adaptersById = Map.copyOf(tmp);
    }

    public MqttV3BusinessProtocolAdapter<?> getRequired(String protocolId) {
        MqttV3BusinessProtocolAdapter<?> adapter = adaptersById.get(protocolId);
        if (adapter == null) {
            throw new MqttConfigurationException("未找到 MQTT V3 协议适配器: " + protocolId, null,
                    Map.of("protocolId", protocolId));
        }
        return adapter;
    }

    public MqttV3BusinessProtocolAdapter<?> route(MqttV3InboundEnvelope envelope) {
        List<MqttV3BusinessProtocolAdapter<?>> matches = adaptersById.values()
            .stream()
            .filter(each -> each.supports(envelope))
            .toList();
        if (matches.isEmpty()) {
            throw new MqttException("MQTT_V3_PROTOCOL_ROUTE_NOT_FOUND", MqttExceptionCategory.PROTOCOL, false,
                    "未找到匹配的 MQTT V3 协议适配器", null,
                    Map.of("topic", envelope.topic(), "clientId", Objects.toString(envelope.clientId(), "")));
        }
        if (matches.size() > 1) {
            throw new MqttException("MQTT_V3_PROTOCOL_ROUTE_AMBIGUOUS", MqttExceptionCategory.PROTOCOL, false,
                    "检测到多个 MQTT V3 协议适配器同时命中同一条入站消息", null, Map.of("topic", envelope.topic(), "matchedAdapters",
                            matches.stream().map(each -> each.getClass().getName()).toList()));
        }
        return matches.get(0);
    }

}
