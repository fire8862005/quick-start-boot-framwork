package org.dw.mqtt.spring.integration.v5.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.mqtt.spring.integration.api.gateway.MqttTransportClient;
import org.dw.mqtt.spring.integration.api.gateway.ProtocolGateway;
import org.dw.mqtt.spring.integration.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.spring.integration.exception.MqttConfigurationException;
import org.dw.mqtt.spring.integration.exception.MqttPublishException;
import org.dw.mqtt.spring.integration.support.MqttExceptionTranslator;
import org.dw.mqtt.spring.integration.support.MqttOperation;
import org.dw.mqtt.spring.integration.v5.support.PahoV5MqttExceptionTranslator;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.integration.mqtt.core.Mqttv5ClientManager;
import org.springframework.integration.mqtt.inbound.Mqttv5PahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.Mqttv5PahoMessageHandler;

class MqttV5AutoConfigurationTest {

    private ApplicationContextRunner contextRunner;

    @BeforeEach
    void setUp() {
        contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqttCoreAutoConfiguration.class, MqttV5AutoConfiguration.class))
                .withBean("springIntegrationMqttV5InboundClientManager",
                        Mqttv5ClientManager.class,
                        () -> new StubMqttv5ClientManager("test-inbound-v5"))
                .withBean("springIntegrationMqttV5OutboundClientManager",
                        Mqttv5ClientManager.class,
                        () -> new StubMqttv5ClientManager("test-outbound-v5"))
                .withPropertyValues(
                        "spring.integration.mqtt.connection.protocol-version=v5",
                        "spring.integration.mqtt.connection.uris[0]=tcp://localhost:1883",
                        "spring.integration.mqtt.inbound.client-id=test-inbound-v5",
                        "spring.integration.mqtt.inbound.subscriptions[0].topic=test/#",
                        "spring.integration.mqtt.inbound.auto-startup=false",
                        "spring.integration.mqtt.outbound.client-id=test-outbound-v5");
    }

    @Test
    void shouldLoadUnifiedGatewayAndTransportClient() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MqttTransportClient.class);
            assertThat(context).hasSingleBean(ProtocolGateway.class);
            assertThat(context).hasSingleBean(Mqttv5PahoMessageDrivenChannelAdapter.class);
            assertThat(context).hasSingleBean(Mqttv5PahoMessageHandler.class);
            assertThat(context).getBean(MqttExceptionTranslator.class).isInstanceOf(PahoV5MqttExceptionTranslator.class);
        });
    }

    @Test
    void shouldTranslateV5PublishException() {
        PahoV5MqttExceptionTranslator translator = new PahoV5MqttExceptionTranslator();

        var translated = translator.translate(
                new org.eclipse.paho.mqttv5.common.MqttException(org.eclipse.paho.mqttv5.common.MqttException.REASON_CODE_INVALID_RETURN_CODE),
                MqttOperation.PUBLISH,
                java.util.Map.of("topic", "demo/topic"));

        assertThat(translated).isInstanceOf(MqttPublishException.class);
        assertThat(translated.getContext()).containsEntry("reasonCode",
                org.eclipse.paho.mqttv5.common.MqttException.REASON_CODE_INVALID_RETURN_CODE);
    }

    @Test
    void shouldFailFastWhenUrisMissing() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqttCoreAutoConfiguration.class, MqttV5AutoConfiguration.class))
                .withPropertyValues(
                        "spring.integration.mqtt.connection.protocol-version=v5",
                        "spring.integration.mqtt.inbound.client-id=test-inbound-v5",
                        "spring.integration.mqtt.inbound.subscriptions[0].topic=test/#",
                        "spring.integration.mqtt.outbound.client-id=test-outbound-v5")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(MqttConfigurationException.class);
                });
    }

    /**
     * 测试环境使用的轻量客户端管理器，避免自动装配测试触发真实 MQTT 连接。
     */
    private static final class StubMqttv5ClientManager extends Mqttv5ClientManager {

        private boolean connected;

        private StubMqttv5ClientManager(String clientId) {
            super(connectionOptions(), clientId);
        }

        @Override
        public void start() {
            connected = true;
        }

        @Override
        public void stop() {
            connected = false;
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        private static MqttConnectionOptions connectionOptions() {
            MqttConnectionOptions options = new MqttConnectionOptions();
            options.setServerURIs(new String[]{"tcp://stub:1883"});
            options.setAutomaticReconnect(true);
            return options;
        }
    }
}
