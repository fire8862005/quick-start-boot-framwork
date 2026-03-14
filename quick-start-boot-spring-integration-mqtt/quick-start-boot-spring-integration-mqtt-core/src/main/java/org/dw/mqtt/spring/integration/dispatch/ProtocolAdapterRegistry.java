package org.dw.mqtt.spring.integration.dispatch;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.spring.integration.config.SpringIntegrationMqttProperties;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.dw.mqtt.spring.integration.exception.ProtocolRouteNotFoundException;

/**
 * 协议适配器注册表。
 */
public class ProtocolAdapterRegistry {

    private final Map<String, BusinessProtocolAdapter<?>> adaptersById;

    public ProtocolAdapterRegistry(Collection<BusinessProtocolAdapter<?>> adapters, SpringIntegrationMqttProperties properties) {
        Map<String, BusinessProtocolAdapter<?>> tmp = new LinkedHashMap<>();
        for (BusinessProtocolAdapter<?> adapter : adapters) {
            BusinessProtocolAdapter<?> existing = tmp.putIfAbsent(adapter.protocolId(), adapter);
            if (existing != null && existing != adapter) {
                throw new MqttConfigurationException("检测到重复的协议标识: " + adapter.protocolId(),
                        null,
                        Map.of("protocolId", adapter.protocolId(),
                                "existing", existing.getClass().getName(),
                                "incoming", adapter.getClass().getName()));
            }
        }
        validatePatternConflict(tmp.values(), properties.getProtocol().isStrictMatcherValidation());
        this.adaptersById = Map.copyOf(tmp);
    }

    /**
     * 返回当前已注册的协议适配器数量。
     */
    public int size() {
        return adaptersById.size();
    }

    /**
     * 按协议标识获取适配器。
     */
    public BusinessProtocolAdapter<?> getRequired(String protocolId) {
        BusinessProtocolAdapter<?> adapter = adaptersById.get(protocolId);
        if (adapter == null) {
            throw new MqttConfigurationException("未找到协议适配器: " + protocolId, null, Map.of("protocolId", protocolId));
        }
        return adapter;
    }

    /**
     * 按入站报文路由协议。
     */
    public BusinessProtocolAdapter<?> route(MqttInboundEnvelope envelope) {
        List<BusinessProtocolAdapter<?>> matches = adaptersById.values().stream()
                .filter(adapter -> adapter.supports(envelope))
                .toList();
        if (matches.isEmpty()) {
            throw new ProtocolRouteNotFoundException("未找到匹配的协议适配器",
                    Map.of("topic", envelope.topic(), "clientId", Objects.toString(envelope.clientId(), "")));
        }
        if (matches.size() > 1) {
            throw new MqttConfigurationException("检测到多个协议适配器同时命中同一条入站消息",
                    null,
                    Map.of("topic", envelope.topic(),
                            "matchedAdapters", matches.stream().map(each -> each.getClass().getName()).toList()));
        }
        return matches.get(0);
    }

    private void validatePatternConflict(Collection<BusinessProtocolAdapter<?>> adapters, boolean strictValidation) {
        if (!strictValidation) {
            return;
        }
        Map<String, String> ownerByPattern = new LinkedHashMap<>();
        for (BusinessProtocolAdapter<?> adapter : adapters) {
            for (String pattern : adapter.inboundTopicPatterns()) {
                if (pattern == null || pattern.isBlank()) {
                    continue;
                }
                String previous = ownerByPattern.putIfAbsent(pattern, adapter.protocolId());
                if (previous != null && !previous.equals(adapter.protocolId())) {
                    throw new MqttConfigurationException("检测到重复的入站主题模式: " + pattern,
                            null,
                            Map.of("pattern", pattern, "previousProtocolId", previous, "protocolId", adapter.protocolId()));
                }
            }
        }
    }
}
