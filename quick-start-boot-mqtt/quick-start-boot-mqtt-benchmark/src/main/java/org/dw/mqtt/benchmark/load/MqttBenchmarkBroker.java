package org.dw.mqtt.benchmark.load;

import java.time.Duration;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * benchmark 专用 mosquitto broker 句柄。
 */
public class MqttBenchmarkBroker implements AutoCloseable {

    private final GenericContainer<?> brokerContainer = new GenericContainer<>(DockerImageName.parse("eclipse-mosquitto:2.0.20"))
            .withCopyFileToContainer(
                    MountableFile.forClasspathResource("mosquitto/mosquitto.conf"),
                    "/mosquitto/config/mosquitto.conf")
            .withExposedPorts(1883)
            .withStartupTimeout(Duration.ofSeconds(30));

    public void start() {
        brokerContainer.start();
    }

    public String brokerUri() {
        return "tcp://" + brokerContainer.getHost() + ":" + brokerContainer.getMappedPort(1883);
    }

    @Override
    public void close() {
        brokerContainer.close();
    }
}
