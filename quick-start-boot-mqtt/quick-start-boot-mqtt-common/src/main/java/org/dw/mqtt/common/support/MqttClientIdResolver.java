package org.dw.mqtt.common.support;

import java.util.Map;
import java.util.UUID;
import org.dw.mqtt.common.exception.MqttConfigurationException;

/**
 * MQTT 客户端标识解析与会话持久化边界校验工具。
 */
public final class MqttClientIdResolver {

    private MqttClientIdResolver() {
    }

    public static boolean isPersistentV3Session(boolean cleanSession) {
        return !cleanSession;
    }

    public static boolean isPersistentV5Session(boolean cleanStart, Long sessionExpiryIntervalSeconds) {
        return !cleanStart || (sessionExpiryIntervalSeconds != null && sessionExpiryIntervalSeconds > 0L);
    }

    public static String resolve(String configuredClientId, String protocolPrefix, String direction,
            boolean persistentSession, String propertyPath) {
        if (configuredClientId != null && !configuredClientId.isBlank()) {
            return configuredClientId.trim();
        }
        if (persistentSession) {
            throw new MqttConfigurationException("持久会话模式下 " + propertyPath + " 不能为空", null,
                    Map.of("propertyPath", propertyPath, "direction", direction));
        }
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return protocolPrefix + "-" + direction + "-" + suffix;
    }

}
