package org.dw.mqtt.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MqttSslPropertiesTest {

    @Test
    void shouldMapTrustStoreWithoutSharingMutableProperties() {
        var properties = MqttSslProperties.create("broker.jks", "secret");
        assertThat(properties).containsEntry("com.ibm.ssl.trustStore", "broker.jks")
            .containsEntry("com.ibm.ssl.trustStorePassword", "secret");
        properties.clear();
        assertThat(MqttSslProperties.create("broker.jks", "secret")).hasSize(2);
        assertThat(MqttSslProperties.create(null, " ")).isEmpty();
    }

}
