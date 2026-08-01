package org.dw.mqtt.common.support;

/**
 * MQTT QoS 校验工具。
 */
public final class MqttQosValidator {

    private MqttQosValidator() {
    }

    public static boolean isValid(int qos) {
        return qos >= 0 && qos <= 2;
    }

    public static void requireValid(int qos) {
        if (!isValid(qos)) {
            throw new IllegalArgumentException("QoS 级别必须在 0 到 2 之间");
        }
    }

}
