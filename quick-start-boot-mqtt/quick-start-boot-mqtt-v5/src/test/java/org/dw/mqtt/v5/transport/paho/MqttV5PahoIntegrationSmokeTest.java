package org.dw.mqtt.v5.transport.paho;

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
import org.dw.mqtt.v5.api.MqttV5BusinessProtocolAdapter;
import org.dw.mqtt.v5.api.MqttV5ProtocolMessageHandler;
import org.dw.mqtt.v5.api.MqttV5ProtocolSendRequest;
import org.dw.mqtt.v5.config.MqttV5Properties;
import org.dw.mqtt.v5.dispatch.MqttV5DefaultInboundFailureHandler;
import org.dw.mqtt.v5.dispatch.MqttV5InboundDispatchService;
import org.dw.mqtt.v5.dispatch.MqttV5ProtocolAdapterRegistry;
import org.dw.mqtt.v5.dispatch.MqttV5ProtocolMessageHandlerRegistry;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5OutboundEnvelope;
import org.dw.mqtt.v5.model.MqttV5Subscription;
import org.dw.mqtt.v5.model.MqttV5UserProperty;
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
class MqttV5PahoIntegrationSmokeTest {

    private static final String TOPIC = "dw/smoke/v5/up";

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
        MqttV5PahoRawClient rawClient = new MqttV5PahoRawClient(properties(),
                dispatchService(handled, new AtomicReference<>(), new AtomicReference<>()),
                new DefaultMqttExceptionTranslator());
        try {
            rawClient.subscribe(new MqttV5Subscription(TOPIC, 1));
            assertThat(MOSQUITTO.execInContainer("sh", "-c", "kill -TERM $(pidof mosquitto)").getExitCode()).isZero();
            await().atMost(Duration.ofSeconds(30)).ignoreExceptions().untilAsserted(() -> {
                rawClient.publish(new MqttV5OutboundEnvelope(TOPIC, "reconnected".getBytes(StandardCharsets.UTF_8), 1,
                        false, org.dw.mqtt.v5.model.MqttV5Properties.empty()));
                assertThat(handled.getCount()).isZero();
            });
        }
        finally {
            rawClient.close();
        }
    }

    @Test
    void shouldStopReconnectThreadsWhenContextIsClosedWhileBrokerIsUnavailable() throws Exception {
        MqttV5Properties clientProperties = properties();
        String inboundClientId = clientProperties.getInbound().getClientId();
        String outboundClientId = clientProperties.getOutbound().getClientId();
        boolean brokerStopped = false;
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(MqttV5PahoRawClient.class, () -> {
                try {
                    return new MqttV5PahoRawClient(clientProperties,
                            dispatchService(new CountDownLatch(1), new AtomicReference<>(), new AtomicReference<>()),
                            new DefaultMqttExceptionTranslator());
                }
                catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            });
            context.refresh();
            MqttV5PahoRawClient rawClient = context.getBean(MqttV5PahoRawClient.class);
            rawClient.subscribe(new MqttV5Subscription("dw/smoke/v5/up", 1));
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
    void shouldPublishToBrokerAndDispatchInboundMessageWithUserProperties() throws Exception {
        CountDownLatch handled = new CountDownLatch(1);
        AtomicReference<SmokePayload> payloadRef = new AtomicReference<>();
        AtomicReference<MqttV5InboundEnvelope> envelopeRef = new AtomicReference<>();
        MqttV5PahoRawClient rawClient = new MqttV5PahoRawClient(properties(),
                dispatchService(handled, payloadRef, envelopeRef), new DefaultMqttExceptionTranslator());
        try {
            rawClient.subscribe(List.of(new MqttV5Subscription(TOPIC, 1)));
            rawClient.publish(new MqttV5OutboundEnvelope(TOPIC, "hello-v5".getBytes(StandardCharsets.UTF_8), 1, false,
                    new org.dw.mqtt.v5.model.MqttV5Properties(List.of(new MqttV5UserProperty("traceId", "trace-v5")),
                            "dw/smoke/v5/reply", "corr-v5".getBytes(StandardCharsets.UTF_8), "text/plain", 1, 60L)));

            assertThat(handled.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(payloadRef.get()).isEqualTo(new SmokePayload("hello-v5"));
            assertThat(envelopeRef.get().topic()).isEqualTo(TOPIC);
            assertThat(envelopeRef.get().properties().userProperties())
                .contains(new MqttV5UserProperty("traceId", "trace-v5"));
            assertThat(envelopeRef.get().properties().responseTopic()).isEqualTo("dw/smoke/v5/reply");
            assertThat(envelopeRef.get().properties().correlationData())
                .isEqualTo("corr-v5".getBytes(StandardCharsets.UTF_8));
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
            try (MqttV5PahoRawClient rawClient = new MqttV5PahoRawClient(properties(),
                    dispatchService(handled, payloadRef, new AtomicReference<>()),
                    new DefaultMqttExceptionTranslator())) {
                rawClient.subscribe(new MqttV5Subscription(TOPIC, 1));
                rawClient.publish(new MqttV5OutboundEnvelope(TOPIC, "stateless-v5".getBytes(StandardCharsets.UTF_8), 1,
                        false, org.dw.mqtt.v5.model.MqttV5Properties.empty()));
                assertThat(handled.await(10, TimeUnit.SECONDS)).isTrue();
                assertThat(payloadRef.get()).isEqualTo(new SmokePayload("stateless-v5"));
            }
        }
        finally {
            System.setProperty("user.dir", originalUserDir);
        }
    }

    private MqttV5Properties properties() {
        MqttV5Properties properties = new MqttV5Properties();
        properties.getConnection()
            .setUris(new String[] { "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883) });
        properties.getInbound().setClientId("v5-smoke-in-" + UUID.randomUUID());
        properties.getOutbound().setClientId("v5-smoke-out-" + UUID.randomUUID());
        return properties;
    }

    private MqttV5InboundDispatchService dispatchService(CountDownLatch handled,
            AtomicReference<SmokePayload> payloadRef, AtomicReference<MqttV5InboundEnvelope> envelopeRef) {
        MqttV5BusinessProtocolAdapter<SmokePayload> adapter = new MqttV5BusinessProtocolAdapter<>() {
            @Override
            public String protocolId() {
                return "smoke";
            }

            @Override
            public List<String> inboundTopicPatterns() {
                return List.of(TOPIC);
            }

            @Override
            public boolean supports(MqttV5InboundEnvelope envelope) {
                return TOPIC.equals(envelope.topic());
            }

            @Override
            public SmokePayload decode(MqttV5InboundEnvelope envelope) {
                return new SmokePayload(new String(envelope.payload(), StandardCharsets.UTF_8));
            }

            @Override
            public MqttV5OutboundEnvelope encode(MqttV5ProtocolSendRequest<SmokePayload> request) {
                return new MqttV5OutboundEnvelope(TOPIC, request.payload().value().getBytes(StandardCharsets.UTF_8), 1,
                        false, org.dw.mqtt.v5.model.MqttV5Properties.empty());
            }
        };
        MqttV5ProtocolMessageHandler<SmokePayload> handler = new MqttV5ProtocolMessageHandler<>() {
            @Override
            public Class<SmokePayload> payloadType() {
                return SmokePayload.class;
            }

            @Override
            public void handle(SmokePayload payload, MqttV5InboundEnvelope envelope) {
                payloadRef.set(payload);
                envelopeRef.set(envelope);
                handled.countDown();
            }
        };
        return new MqttV5InboundDispatchService(new MqttV5ProtocolAdapterRegistry(List.of(adapter)),
                new MqttV5ProtocolMessageHandlerRegistry(List.of(handler)), List.of(),
                new MqttV5DefaultInboundFailureHandler(null));
    }

    private record SmokePayload(String value) {
    }

}
