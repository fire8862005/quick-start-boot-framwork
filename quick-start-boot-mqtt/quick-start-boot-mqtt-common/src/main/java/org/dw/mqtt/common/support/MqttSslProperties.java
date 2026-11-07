package org.dw.mqtt.common.support;

import java.util.Properties;

/**
 * Paho 双栈共用的 JSSE trustStore 配置。
 */
public final class MqttSslProperties {

    private MqttSslProperties() {
    }

    public static Properties create(String trustStore, String password) {
        Properties properties = new Properties();
        putIfNotBlank(properties, "com.ibm.ssl.trustStore", trustStore);
        putIfNotBlank(properties, "com.ibm.ssl.trustStorePassword", password);
        return properties;
    }

    private static void putIfNotBlank(Properties properties, String key, String value) {
        if (value != null && !value.isBlank()) {
            properties.setProperty(key, value);
        }
    }

}
