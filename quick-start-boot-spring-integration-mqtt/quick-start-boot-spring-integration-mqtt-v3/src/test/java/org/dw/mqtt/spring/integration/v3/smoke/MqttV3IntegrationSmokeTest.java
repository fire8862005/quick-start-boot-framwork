package org.dw.mqtt.spring.integration.v3.smoke;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.dw.mqtt.spring.integration.api.gateway.MqttTransportClient;
import org.dw.mqtt.spring.integration.api.gateway.ProtocolGateway;
import org.dw.mqtt.spring.integration.api.model.MqttInboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.spring.integration.api.model.ProtocolSendRequest;
import org.dw.mqtt.spring.integration.api.model.PublishResult;
import org.dw.mqtt.spring.integration.api.spi.BusinessProtocolAdapter;
import org.dw.mqtt.spring.integration.api.spi.ProtocolMessageHandler;
import org.dw.mqtt.spring.integration.config.MqttCoreAutoConfiguration;
import org.dw.mqtt.spring.integration.v3.config.MqttV3AutoConfiguration;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.integration.mqtt.core.Mqttv3ClientManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * MQTT v3 端到端烟雾测试。
 */
@Testcontainers(disabledWithoutDocker = true)
class MqttV3IntegrationSmokeTest {

    private static final String INBOUND_TOPIC = "device/test/up";
    private static final String OUTBOUND_TOPIC = "device/test/down";

    @Container
    static final GenericContainer<?> MOSQUITTO = new GenericContainer<>(DockerImageName.parse("eclipse-mosquitto:2.0.20"))
            .withCopyFileToContainer(
                    MountableFile.forClasspathResource("mosquitto/mosquitto.conf"),
                    "/mosquitto/config/mosquitto.conf")
            .withExposedPorts(1883)
            .withStartupTimeout(Duration.ofSeconds(30));

    @Test
    void shouldConnectPublishDispatchAndDisconnect() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MqttCoreAutoConfiguration.class, MqttV3AutoConfiguration.class))
                .withBean(DeviceUpProtocolAdapter.class, DeviceUpProtocolAdapter::new)
                .withBean(CapturingHandler.class, CapturingHandler::new)
                .withPropertyValues(
                        "spring.integration.mqtt.connection.protocol-version=v3",
                        "spring.integration.mqtt.connection.uris[0]=" + brokerUri(),
                        "spring.integration.mqtt.connection.connection-timeout=5",
                        "spring.integration.mqtt.inbound.client-id=test-inbound-v3-smoke",
                        "spring.integration.mqtt.inbound.subscriptions[0].topic=" + INBOUND_TOPIC,
                        "spring.integration.mqtt.inbound.allowed-topic-patterns[0]=" + INBOUND_TOPIC,
                        "spring.integration.mqtt.inbound.auto-startup=true",
                        "spring.integration.mqtt.outbound.client-id=test-outbound-v3-smoke",
                        "spring.integration.mqtt.outbound.default-topic=" + OUTBOUND_TOPIC)
                .run(context -> {
                    ProtocolGateway protocolGateway = context.getBean(ProtocolGateway.class);
                    MqttTransportClient mqttTransportClient = context.getBean(MqttTransportClient.class);
                    CapturingHandler capturingHandler = context.getBean(CapturingHandler.class);
                    Mqttv3ClientManager inboundClientManager =
                            context.getBean("springIntegrationMqttV3InboundClientManager", Mqttv3ClientManager.class);

                    assertConnected(inboundClientManager::isConnected, "v3 入站 client manager 未连接 broker");
                    pauseForSubscription();

                    CountDownLatch outboundLatch = new CountDownLatch(1);
                    CopyOnWriteArrayList<String> outboundPayloads = new CopyOnWriteArrayList<>();
                    MqttClient outboundSubscriber = new MqttClient(brokerUri(), "test-v3-out-subscriber", new MemoryPersistence());
                    MqttClient inboundPublisher = new MqttClient(brokerUri(), "test-v3-in-publisher", new MemoryPersistence());
                    try {
                        MqttConnectOptions connectOptions = connectOptions();
                        outboundSubscriber.connect(connectOptions);
                        outboundSubscriber.subscribe(OUTBOUND_TOPIC, (topic, message) -> {
                            outboundPayloads.add(new String(message.getPayload(), StandardCharsets.UTF_8));
                            outboundLatch.countDown();
                        });
                        inboundPublisher.connect(connectOptions);

                        PublishResult publishResult = protocolGateway.send(ProtocolSendRequest.of(
                                "device-up",
                                new DeviceUpMessage("hello-v3")));

                        assertThat(publishResult.topic()).isEqualTo(OUTBOUND_TOPIC);
                        assertThat(outboundLatch.await(10, TimeUnit.SECONDS)).isTrue();
                        assertThat(outboundPayloads).containsExactly("hello-v3");

                        assertThat(publishUntilHandled(inboundPublisher, INBOUND_TOPIC, "hello-inbound-v3", capturingHandler)).isTrue();
                        assertThat(capturingHandler.payloadBodies()).contains("hello-inbound-v3");

                        context.close();
                        assertThat(mqttTransportClient.isConnected()).isFalse();
                    } finally {
                        disconnectQuietly(inboundPublisher);
                        disconnectQuietly(outboundSubscriber);
                    }
                });
    }

    private void assertConnected(java.util.function.BooleanSupplier booleanSupplier, String message) {
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(10);
        while (System.currentTimeMillis() < deadline) {
            if (booleanSupplier.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        Assertions.fail(message);
    }

    private String brokerUri() {
        return "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883);
    }

    private MqttConnectOptions connectOptions() {
        MqttConnectOptions connectOptions = new MqttConnectOptions();
        connectOptions.setServerURIs(new String[]{brokerUri()});
        connectOptions.setAutomaticReconnect(true);
        return connectOptions;
    }

    private void disconnectQuietly(MqttClient mqttClient) {
        if (mqttClient == null) {
            return;
        }
        try {
            if (mqttClient.isConnected()) {
                mqttClient.disconnect();
            }
        } catch (Exception ignored) {
        }
        try {
            mqttClient.close();
        } catch (Exception ignored) {
        }
    }

    private boolean publishUntilHandled(MqttClient publisher, String topic, String body, CapturingHandler capturingHandler)
            throws Exception {
        for (int index = 0; index < 5; index++) {
            publisher.publish(topic, body.getBytes(StandardCharsets.UTF_8), 1, false);
            if (capturingHandler.awaitMessage(2)) {
                return true;
            }
        }
        return false;
    }

    private void pauseForSubscription() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            Assertions.fail("等待订阅生效时被中断");
        }
    }

    private record DeviceUpMessage(String body) {
    }

    /**
     * 示例协议适配器，负责将 MQTT 报文和业务消息互转。
     */
    static final class DeviceUpProtocolAdapter implements BusinessProtocolAdapter<DeviceUpMessage> {

        @Override
        public String protocolId() {
            return "device-up";
        }

        @Override
        public Class<DeviceUpMessage> payloadType() {
            return DeviceUpMessage.class;
        }

        @Override
        public List<String> inboundTopicPatterns() {
            return List.of(INBOUND_TOPIC);
        }

        @Override
        public boolean supports(MqttInboundEnvelope envelope) {
            return INBOUND_TOPIC.equals(envelope.topic());
        }

        @Override
        public DeviceUpMessage decode(MqttInboundEnvelope envelope) {
            return new DeviceUpMessage(new String(envelope.payload(), StandardCharsets.UTF_8));
        }

        @Override
        public MqttOutboundEnvelope encode(ProtocolSendRequest<DeviceUpMessage> request) {
            return new MqttOutboundEnvelope(
                    OUTBOUND_TOPIC,
                    request.payload().body().getBytes(StandardCharsets.UTF_8),
                    1,
                    false,
                    Map.of("protocolId", request.protocolId()));
        }
    }

    /**
     * 示例业务处理器，用于校验消息已回流到业务层。
     */
    static final class CapturingHandler implements ProtocolMessageHandler<DeviceUpMessage> {

        private final CountDownLatch countDownLatch = new CountDownLatch(1);
        private final List<String> payloadBodies = new CopyOnWriteArrayList<>();

        @Override
        public Class<DeviceUpMessage> payloadType() {
            return DeviceUpMessage.class;
        }

        @Override
        public void handle(DeviceUpMessage payload, MqttInboundEnvelope envelope) {
            payloadBodies.add(payload.body());
            countDownLatch.countDown();
        }

        boolean awaitMessage() {
            return awaitMessage(10);
        }

        boolean awaitMessage(int timeoutSeconds) {
            try {
                return countDownLatch.await(timeoutSeconds, TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }

        List<String> payloadBodies() {
            return payloadBodies;
        }
    }
}
