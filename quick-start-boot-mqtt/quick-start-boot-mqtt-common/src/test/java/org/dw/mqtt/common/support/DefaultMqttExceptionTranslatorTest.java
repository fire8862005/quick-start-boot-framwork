package org.dw.mqtt.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.dw.mqtt.common.exception.MqttConnectionException;
import org.dw.mqtt.common.exception.MqttException;
import org.dw.mqtt.common.exception.MqttPublishException;
import org.dw.mqtt.common.exception.MqttSubscribeException;
import org.junit.jupiter.api.Test;

class DefaultMqttExceptionTranslatorTest {

    @Test
    void shouldTranslateEveryOperationAndPreserveContext() {
        var translator = new DefaultMqttExceptionTranslator();
        var cause = new IllegalStateException("transport");
        var context = Map.<String, Object>of("clientId", "in");
        for (MqttOperation operation : MqttOperation.values()) {
            MqttException error = translator.translate(cause, operation, context);
            Class<?> expected = switch (operation) {
                case CONNECT, DISCONNECT, CALLBACK -> MqttConnectionException.class;
                case PUBLISH -> MqttPublishException.class;
                case SUBSCRIBE, UNSUBSCRIBE -> MqttSubscribeException.class;
            };
            assertThat(error).isInstanceOf(expected).hasCause(cause);
            assertThat(error.getContext()).isEqualTo(context);
            assertThat(translator.translate(error, operation, Map.of())).isSameAs(error);
        }
    }

}
