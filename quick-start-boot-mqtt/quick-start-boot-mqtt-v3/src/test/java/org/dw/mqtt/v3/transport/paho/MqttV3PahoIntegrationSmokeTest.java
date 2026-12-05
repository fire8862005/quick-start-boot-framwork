package org.dw.mqtt.v3.transport.paho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.dw.mqtt.common.support.DefaultMqttExceptionTranslator;
import org.dw.mqtt.v3.api.MqttV3BusinessProtocolAdapter;
import org.dw.mqtt.v3.api.MqttV3ProtocolMessageHandler;
import org.dw.mqtt.v3.config.MqttV3Properties;
import org.dw.mqtt.v3.dispatch.MqttV3DefaultInboundFailureHandler;
import org.dw.mqtt.v3.dispatch.MqttV3InboundDispatchService;
import org.dw.mqtt.v3.dispatch.MqttV3ProtocolAdapterRegistry;
import org.dw.mqtt.v3.dispatch.MqttV3ProtocolMessageHandlerRegistry;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3OutboundEnvelope;
import org.dw.mqtt.v3.model.MqttV3Subscription;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

@Testcontainers(disabledWithoutDocker = false)
class MqttV3PahoIntegrationSmokeTest {

    private static final String TOPIC = "dw/smoke/v3/up";

    @Container
    private static final GenericContainer<?> MOSQUITTO = new GenericContainer<>(
            DockerImageName.parse("eclipse-mosquitto:2"))
        .withExposedPorts(1883)
        .withCommand("sh", "-c", "while true; do mosquitto -c /mosquitto/config/mosquitto.conf; done")
        .withCopyFileToContainer(MountableFile.forClasspathResource("mosquitto/mosquitto.conf"),
                "/mosquitto/config/mosquitto.conf")
        .waitingFor(Wait.forListeningPort())
        .withStartupTimeout(Duration.ofSeconds(30));

    @Test
    void shouldResumeInboundDeliveryAfterBrokerRestart() throws Exception {
        CountDownLatch handled = new CountDownLatch(1);
        MqttV3PahoRawClient rawClient = new MqttV3PahoRawClient(properties(),
                dispatchService(handled, new AtomicReference<>(), new AtomicReference<>()),
                new DefaultMqttExceptionTranslator());
        try {
            rawClient.subscribe(new MqttV3Subscription(TOPIC, 1));
            assertThat(MOSQUITTO.execInContainer("sh", "-c", "kill -TERM $(pidof mosquitto)").getExitCode()).isZero();
            await().atMost(Duration.ofSeconds(30)).ignoreExceptions().untilAsserted(() -> {
                rawClient.publish(
                        new MqttV3OutboundEnvelope(TOPIC, "reconnected".getBytes(StandardCharsets.UTF_8), 1, false));
                assertThat(handled.getCount()).isZero();
            });
        }
        finally {
            rawClient.close();
        }
    }

    @Test
    void shouldStopReconnectThreadsWhenContextIsClosedWhileBrokerIsUnavailable() throws Exception {
        MqttV3Properties clientProperties = properties();
        String inboundClientId = clientProperties.getInbound().getClientId();
        String outboundClientId = clientProperties.getOutbound().getClientId();
        boolean brokerStopped = false;
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(MqttV3PahoRawClient.class, () -> {
                try {
                    return new MqttV3PahoRawClient(clientProperties,
                            dispatchService(new CountDownLatch(1), new AtomicReference<>(), new AtomicReference<>()),
                            new DefaultMqttExceptionTranslator());
                }
                catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            });
            context.refresh();
            MqttV3PahoRawClient rawClient = context.getBean(MqttV3PahoRawClient.class);
            rawClient.subscribe(new MqttV3Subscription("dw/smoke/v3/up", 1));
            rawClient.connect();
            MOSQUITTO.stop();
            brokerStopped = true;

            await().atMost(Duration.ofSeconds(10))
                .until(() -> reconnectThreadCount(inboundClientId, outboundClientId) >= 2);

            context.close();
            await().atMost(Duration.ofSeconds(3))
                .until(() -> reconnectThreadCount(inboundClientId, outboundClientId) == 0);
        }
        finally {
            if (brokerStopped) {
                MOSQUITTO.start();
            }
        }
    }

    private static long reconnectThreadCount(String inboundClientId, String outboundClientId) {
        String threadPrefix = "MQTT Framework Reconnect-" + inboundClientId + "-" + outboundClientId + "-";
        String inboundPahoThread = "MQTT Reconnect: " + inboundClientId;
        String outboundPahoThread = "MQTT Reconnect: " + outboundClientId;
        return Thread.getAllStackTraces()
            .keySet()
            .stream()
            .filter(Thread::isAlive)
            .filter(thread -> thread.getName().startsWith(threadPrefix) || inboundPahoThread.equals(thread.getName())
                    || outboundPahoThread.equals(thread.getName()))
            .count();
    }

    @Test
    void shouldPublishToBrokerAndDispatchInboundMessage() throws Exception {
        CountDownLatch handled = new CountDownLatch(1);
        AtomicReference<SmokePayload> payloadRef = new AtomicReference<>();
        AtomicReference<MqttV3InboundEnvelope> envelopeRef = new AtomicReference<>();
        MqttV3PahoRawClient rawClient = new MqttV3PahoRawClient(properties(),
                dispatchService(handled, payloadRef, envelopeRef), new DefaultMqttExceptionTranslator());
        try {
            rawClient.subscribe(List.of(new MqttV3Subscription(TOPIC, 1)));
            rawClient.publish(new MqttV3OutboundEnvelope(TOPIC, "hello-v3".getBytes(StandardCharsets.UTF_8), 1, false));

            assertThat(handled.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(payloadRef.get()).isEqualTo(new SmokePayload("hello-v3"));
            assertThat(envelopeRef.get().topic()).isEqualTo(TOPIC);
            assertThat(envelopeRef.get().qos()).isEqualTo(1);
        }
        finally {
            rawClient.close();
        }
    }

    @Test
    void shouldPublishAndReceiveStatelessWhenUserDirNotWritable(@TempDir Path tempDir) throws Exception {
        Path notADirectory = Files.writeString(tempDir.resolve("readonly-file"), "x");
        String originalUserDir = System.getProperty("user.dir");
        CountDownLatch handled = new CountDownLatch(1);
        AtomicReference<SmokePayload> payloadRef = new AtomicReference<>();
        try {
            System.setProperty("user.dir", notADirectory.toString());
            try (MqttV3PahoRawClient rawClient = new MqttV3PahoRawClient(properties(),
                    dispatchService(handled, payloadRef, new AtomicReference<>()),
                    new DefaultMqttExceptionTranslator())) {
                rawClient.subscribe(new MqttV3Subscription(TOPIC, 1));
                rawClient.publish(
                        new MqttV3OutboundEnvelope(TOPIC, "stateless-v3".getBytes(StandardCharsets.UTF_8), 1, false));
                assertThat(handled.await(10, TimeUnit.SECONDS)).isTrue();
                assertThat(payloadRef.get()).isEqualTo(new SmokePayload("stateless-v3"));
            }
        }
        finally {
            System.setProperty("user.dir", originalUserDir);
        }
    }

    private MqttV3Properties properties() {
        MqttV3Properties properties = new MqttV3Properties();
        properties.getConnection()
            .setUris(new String[] { "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883) });
        properties.getInbound().setClientId("v3-smoke-in-" + UUID.randomUUID());
        properties.getOutbound().setClientId("v3-smoke-out-" + UUID.randomUUID());
        return properties;
    }

    private MqttV3InboundDispatchService dispatchService(CountDownLatch handled,
            AtomicReference<SmokePayload> payloadRef, AtomicReference<MqttV3InboundEnvelope> envelopeRef) {
        MqttV3BusinessProtocolAdapter<SmokePayload> adapter = new MqttV3BusinessProtocolAdapter<>() {
            @Override
            public String protocolId() {
                return "smoke";
            }

            @Override
            public List<String> inboundTopicPatterns() {
                return List.of(TOPIC);
            }

            @Override
            public boolean supports(MqttV3InboundEnvelope envelope) {
                return TOPIC.equals(envelope.topic());
            }

            @Override
            public SmokePayload decode(MqttV3InboundEnvelope envelope) {
                return new SmokePayload(new String(envelope.payload(), StandardCharsets.UTF_8));
            }

            @Override
            public MqttV3OutboundEnvelope encode(org.dw.mqtt.v3.api.MqttV3ProtocolSendRequest<SmokePayload> request) {
                return new MqttV3OutboundEnvelope(TOPIC, request.payload().value().getBytes(StandardCharsets.UTF_8), 1,
                        false);
            }
        };
        MqttV3ProtocolMessageHandler<SmokePayload> handler = new MqttV3ProtocolMessageHandler<>() {
            @Override
            public Class<SmokePayload> payloadType() {
                return SmokePayload.class;
            }

            @Override
            public void handle(SmokePayload payload, MqttV3InboundEnvelope envelope) {
                payloadRef.set(payload);
                envelopeRef.set(envelope);
                handled.countDown();
            }
        };
        return new MqttV3InboundDispatchService(new MqttV3ProtocolAdapterRegistry(List.of(adapter)),
                new MqttV3ProtocolMessageHandlerRegistry(List.of(handler)), List.of(),
                new MqttV3DefaultInboundFailureHandler(null));
    }

    private record SmokePayload(String value) {
    }

}
