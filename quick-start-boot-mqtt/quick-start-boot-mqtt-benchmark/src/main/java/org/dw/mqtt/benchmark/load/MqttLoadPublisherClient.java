package org.dw.mqtt.benchmark.load;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.LockSupport;

import org.dw.mqtt.benchmark.support.BenchmarkPayloadCodec;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * benchmark publisher 客户端。
 * <p>
 * 这里直接操作 Paho 客户端，而不是走框架自己的 `ProtocolGateway`，
 * 目的是把“发压的一侧”尽量做薄，只保留连接、并发发送和限速控制，
 * 避免把额外业务逻辑混入吞吐结果。
 */
public final class MqttLoadPublisherClient {

    private MqttLoadPublisherClient() {
    }

    public static PublisherRunStats run(MqttBenchmarkScenario scenario, String brokerUri, int durationSeconds) throws Exception {
        List<ManagedPublisherClient> clients = createClients(scenario, brokerUri);
        List<List<ManagedPublisherClient>> partitions = partitionClients(clients, scenario.publisherCount());
        LongAdder sentMessages = new LongAdder();
        LongAdder errorCount = new LongAdder();
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(scenario.publisherCount());
        List<Future<?>> futures = new ArrayList<>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(durationSeconds);

        try {
            for (int workerIndex = 0; workerIndex < partitions.size(); workerIndex++) {
                int publisherIndex = workerIndex;
                List<ManagedPublisherClient> assignedClients = partitions.get(workerIndex);
                // 每个 publisher 线程固定持有自己的一组连接，
                // 这样更容易观察“线程数变化”和“连接数变化”对结果的影响。
                futures.add(executorService.submit(() -> runPublisher(
                        scenario,
                        publisherIndex,
                        assignedClients,
                        deadline,
                        startSignal,
                        sentMessages,
                        errorCount)));
            }
            startSignal.countDown();
            for (Future<?> future : futures) {
                future.get(durationSeconds + 30L, TimeUnit.SECONDS);
            }
        } finally {
            executorService.shutdownNow();
            executorService.awaitTermination(10, TimeUnit.SECONDS);
            closeClients(clients);
        }
        return new PublisherRunStats(sentMessages.longValue(), errorCount.longValue());
    }

    private static void runPublisher(MqttBenchmarkScenario scenario,
                                     int publisherIndex,
                                     List<ManagedPublisherClient> assignedClients,
                                     long deadline,
                                     CountDownLatch startSignal,
                                     LongAdder sentMessages,
                                     LongAdder errorCount) {
        // 所有 publisher 统一等起跑信号，避免线程启动时间差把采样前几秒拉斜。
        await(startSignal);
        long nextPermitAt = System.nanoTime();
        int clientIndex = 0;
        int topicIndex = publisherIndex % scenario.topicCount();
        while (System.nanoTime() < deadline) {
            if (scenario.targetMessagesPerSecondPerPublisher() > 0) {
                // 非 0 表示启用“每个 publisher 独立限速”，常用于排查
                // broker 或客户端在固定目标速率下的稳定区间。
                long intervalNanos = TimeUnit.SECONDS.toNanos(1) / scenario.targetMessagesPerSecondPerPublisher();
                long waitNanos = nextPermitAt - System.nanoTime();
                if (waitNanos > 0) {
                    LockSupport.parkNanos(waitNanos);
                }
                nextPermitAt += intervalNanos;
            }

            ManagedPublisherClient client = assignedClients.get(clientIndex % assignedClients.size());
            String topic = topic(topicIndex % scenario.topicCount());
            topicIndex++;
            clientIndex++;
            try {
                // 连接和 topic 都采用轮转分配：
                // 1. 让多个连接都能持续承压；
                // 2. 避免所有线程长期打在同一个 topic 上。
                client.publish(
                        topic,
                        BenchmarkPayloadCodec.encode(System.nanoTime(), scenario.messageSizeBytes()),
                        scenario.qos());
                sentMessages.increment();
            } catch (Exception exception) {
                errorCount.increment();
            }
        }
    }

    private static List<ManagedPublisherClient> createClients(MqttBenchmarkScenario scenario, String brokerUri) throws Exception {
        return switch (scenario.transport()) {
            case PAHO_V3, SPRING_INTEGRATION_V3 -> createV3Clients(scenario, brokerUri);
            case PAHO_V5, SPRING_INTEGRATION_V5 -> createV5Clients(scenario, brokerUri);
        };
    }

    private static List<ManagedPublisherClient> createV3Clients(MqttBenchmarkScenario scenario, String brokerUri) throws Exception {
        List<ManagedPublisherClient> clients = new ArrayList<>();
        MqttConnectOptions connectOptions = new MqttConnectOptions();
        connectOptions.setServerURIs(new String[]{brokerUri});
        connectOptions.setCleanSession(true);
        connectOptions.setAutomaticReconnect(false);
        for (int index = 0; index < scenario.connectionCount(); index++) {
            MqttClient mqttClient = new MqttClient(
                    brokerUri,
                    "mqtt-benchmark-publisher-v3-" + System.nanoTime() + '-' + index,
                    new MemoryPersistence());
            mqttClient.connect(connectOptions);
            clients.add(new V3PublisherClient(mqttClient));
        }
        return clients;
    }

    private static List<ManagedPublisherClient> createV5Clients(MqttBenchmarkScenario scenario, String brokerUri) throws Exception {
        List<ManagedPublisherClient> clients = new ArrayList<>();
        org.eclipse.paho.mqttv5.client.MqttConnectionOptions connectOptions =
                new org.eclipse.paho.mqttv5.client.MqttConnectionOptions();
        connectOptions.setServerURIs(new String[]{brokerUri});
        connectOptions.setCleanStart(true);
        connectOptions.setAutomaticReconnect(false);
        for (int index = 0; index < scenario.connectionCount(); index++) {
            org.eclipse.paho.mqttv5.client.MqttAsyncClient mqttClient =
                    new org.eclipse.paho.mqttv5.client.MqttAsyncClient(
                            brokerUri,
                            "mqtt-benchmark-publisher-v5-" + System.nanoTime() + '-' + index);
            mqttClient.connect(connectOptions).waitForCompletion();
            clients.add(new V5PublisherClient(mqttClient));
        }
        return clients;
    }

    private static List<List<ManagedPublisherClient>> partitionClients(List<ManagedPublisherClient> clients, int publisherCount) {
        List<List<ManagedPublisherClient>> partitions = new ArrayList<>();
        for (int index = 0; index < publisherCount; index++) {
            partitions.add(new ArrayList<>());
        }
        for (int index = 0; index < clients.size(); index++) {
            partitions.get(index % publisherCount).add(clients.get(index));
        }
        // `MqttBenchmarkScenario` 已保证 publisherCount <= connectionCount，
        // 所以这里不会出现某个 publisher 没有可用连接的情况。
        return partitions;
    }

    private static void closeClients(List<ManagedPublisherClient> clients) {
        for (ManagedPublisherClient client : clients) {
            client.closeQuietly();
        }
    }

    private static String topic(int topicIndex) {
        return "benchmark/" + topicIndex + "/up";
    }

    private static void await(CountDownLatch startSignal) {
        try {
            startSignal.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待 benchmark publisher 起跑信号时被中断", interruptedException);
        }
    }

    private interface ManagedPublisherClient {

        void publish(String topic, byte[] payload, int qos) throws Exception;

        /**
         * 关闭异常统一吞掉，避免清理阶段的噪音覆盖真正的 benchmark 结果。
         */
        void closeQuietly();
    }

    private static final class V3PublisherClient implements ManagedPublisherClient {

        private final MqttClient mqttClient;

        private V3PublisherClient(MqttClient mqttClient) {
            this.mqttClient = mqttClient;
        }

        @Override
        public void publish(String topic, byte[] payload, int qos) throws Exception {
            mqttClient.publish(topic, payload, qos, false);
        }

        @Override
        public void closeQuietly() {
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
    }

    private static final class V5PublisherClient implements ManagedPublisherClient {

        private final org.eclipse.paho.mqttv5.client.MqttAsyncClient mqttClient;

        private V5PublisherClient(org.eclipse.paho.mqttv5.client.MqttAsyncClient mqttClient) {
            this.mqttClient = mqttClient;
        }

        @Override
        public void publish(String topic, byte[] payload, int qos) throws Exception {
            org.eclipse.paho.mqttv5.common.MqttMessage message = new org.eclipse.paho.mqttv5.common.MqttMessage(payload);
            message.setQos(qos);
            message.setRetained(false);
            mqttClient.publish(topic, message).waitForCompletion();
        }

        @Override
        public void closeQuietly() {
            try {
                if (mqttClient.isConnected()) {
                    mqttClient.disconnect().waitForCompletion();
                }
            } catch (Exception ignored) {
            }
            try {
                mqttClient.close();
            } catch (Exception ignored) {
            }
        }
    }
}
