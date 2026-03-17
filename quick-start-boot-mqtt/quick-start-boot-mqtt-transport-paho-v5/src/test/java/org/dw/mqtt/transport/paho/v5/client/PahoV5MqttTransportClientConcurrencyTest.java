package org.dw.mqtt.transport.paho.v5.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;

import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.SubscriptionSpec;
import org.dw.mqtt.config.MqttModuleProperties;
import org.dw.mqtt.dispatch.InboundDispatchService;
import org.dw.mqtt.dispatch.ProtocolAdapterRegistry;
import org.dw.mqtt.dispatch.ProtocolMessageHandlerRegistry;
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.MqttToken;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.Test;

class PahoV5MqttTransportClientConcurrencyTest {

    @Test
    void shouldConnectOutboundOnlyOnceWhenPublishingConcurrently() throws Exception {
        BlockingMqttAsyncClient outboundClient = new BlockingMqttAsyncClient("publish-outbound-v5");
        outboundClient.blockConnect();
        PahoV5MqttTransportClient transportClient = new PahoV5MqttTransportClient(
                outboundOnlyProperties(),
                newNoopDispatchService(),
                failFastTranslator(),
                null,
                outboundClient,
                new MqttConnectionOptions(),
                new MqttConnectionOptions());

        ConcurrentExecution execution = runConcurrently(8, () -> transportClient.publish(sampleEnvelope("device/test/out")));
        try {
            assertThat(outboundClient.awaitConnectInvocation()).isTrue();
            assertThat(waitForCalls(outboundClient::connectCalls, 1)).isTrue();
            outboundClient.releaseConnect();
            execution.await();
        } finally {
            execution.close();
        }

        assertThat(outboundClient.connectCalls()).isEqualTo(1);
        assertThat(outboundClient.publishCalls()).isEqualTo(8);
        assertThat(transportClient.isConnected()).isTrue();
    }

    @Test
    void shouldConnectInboundOnlyOnceWhenSubscribingConcurrently() throws Exception {
        BlockingMqttAsyncClient inboundClient = new BlockingMqttAsyncClient("subscribe-inbound-v5");
        inboundClient.blockConnect();
        PahoV5MqttTransportClient transportClient = new PahoV5MqttTransportClient(
                inboundOnlyProperties(),
                newNoopDispatchService(),
                failFastTranslator(),
                inboundClient,
                null,
                new MqttConnectionOptions(),
                new MqttConnectionOptions());

        ConcurrentExecution execution = runConcurrently(8,
                () -> transportClient.subscribe(List.of(new SubscriptionSpec("device/+/up", 1))));
        try {
            assertThat(inboundClient.awaitConnectInvocation()).isTrue();
            assertThat(waitForCalls(inboundClient::connectCalls, 1)).isTrue();
            inboundClient.releaseConnect();
            execution.await();
        } finally {
            execution.close();
        }

        assertThat(inboundClient.connectCalls()).isEqualTo(1);
        assertThat(inboundClient.subscribeCalls()).isEqualTo(8);
        assertThat(transportClient.isConnected()).isTrue();
    }

    @Test
    void shouldExposeConnectionStateSafelyWhileConnectIsInFlight() throws Exception {
        BlockingMqttAsyncClient outboundClient = new BlockingMqttAsyncClient("state-outbound-v5");
        outboundClient.blockConnect();
        PahoV5MqttTransportClient transportClient = new PahoV5MqttTransportClient(
                outboundOnlyProperties(),
                newNoopDispatchService(),
                failFastTranslator(),
                null,
                outboundClient,
                new MqttConnectionOptions(),
                new MqttConnectionOptions());

        ExecutorService executorService = Executors.newFixedThreadPool(2);
        try {
            Future<?> publishFuture = executorService.submit(() -> transportClient.publish(sampleEnvelope("device/test/state")));
            assertThat(outboundClient.awaitConnectInvocation()).isTrue();

            Future<Boolean> probeFuture = executorService.submit(transportClient::isConnected);
            assertThat(probeFuture.get(5, TimeUnit.SECONDS)).isFalse();

            outboundClient.releaseConnect();
            publishFuture.get(5, TimeUnit.SECONDS);

            assertThat(transportClient.isConnected()).isTrue();
        } finally {
            executorService.shutdown();
            assertThat(executorService.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    private static MqttModuleProperties outboundOnlyProperties() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setEnabled(false);
        properties.getOutbound().setEnabled(true);
        properties.getOutbound().setClientId("test-outbound-v5");
        return properties;
    }

    private static MqttModuleProperties inboundOnlyProperties() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setEnabled(true);
        properties.getInbound().setClientId("test-inbound-v5");
        properties.getOutbound().setEnabled(false);
        return properties;
    }

    private static InboundDispatchService newNoopDispatchService() {
        return new InboundDispatchService(
                new ProtocolAdapterRegistry(List.of(), new MqttModuleProperties()),
                new ProtocolMessageHandlerRegistry(List.of()),
                List.of(),
                (envelope, failure) -> {
                });
    }

    private static MqttExceptionTranslator failFastTranslator() {
        return (throwable, operation, context) -> {
            throw new AssertionError("当前并发测试不应进入异常翻译器: " + operation, throwable);
        };
    }

    private static MqttOutboundEnvelope sampleEnvelope(String topic) {
        return new MqttOutboundEnvelope(topic, "payload".getBytes(), 1, false, Map.of("scene", "concurrency"));
    }

    private static ConcurrentExecution runConcurrently(int concurrency, Runnable task) {
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(concurrency);
        java.util.ArrayList<Future<?>> futures = new java.util.ArrayList<>();
        for (int index = 0; index < concurrency; index++) {
            futures.add(executorService.submit(() -> {
                await(startSignal);
                task.run();
            }));
        }
        startSignal.countDown();
        return new ConcurrentExecution(executorService, futures);
    }

    private static boolean waitForCalls(IntSupplier supplier, int expected) {
        long deadline = System.currentTimeMillis() + TimeUnit.MILLISECONDS.toMillis(200);
        while (System.currentTimeMillis() < deadline) {
            if (supplier.getAsInt() >= expected) {
                return true;
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return supplier.getAsInt() >= expected;
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new AssertionError("等待并发测试起跑信号时被中断", interruptedException);
        }
    }

    private static final class BlockingMqttAsyncClient extends MqttAsyncClient {

        private final AtomicInteger connectCalls = new AtomicInteger();
        private final AtomicInteger publishCalls = new AtomicInteger();
        private final AtomicInteger subscribeCalls = new AtomicInteger();
        private final CountDownLatch connectInvoked = new CountDownLatch(1);
        private final CountDownLatch releaseConnect = new CountDownLatch(1);
        private volatile boolean blockConnect;
        private volatile boolean connected;
        @SuppressWarnings("unused")
        private volatile MqttCallback callback;

        private BlockingMqttAsyncClient(String clientId) throws org.eclipse.paho.mqttv5.common.MqttException {
            super("tcp://stub:1883", clientId);
        }

        @Override
        public IMqttToken connect(MqttConnectionOptions options) {
            connectCalls.incrementAndGet();
            connectInvoked.countDown();
            if (blockConnect) {
                await(releaseConnect);
            }
            connected = true;
            return new ImmediateToken();
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public IMqttToken publish(String topic, MqttMessage message) {
            publishCalls.incrementAndGet();
            return new ImmediateToken(100 + publishCalls.get());
        }

        @Override
        public IMqttToken subscribe(String[] topicFilters, int[] qos) {
            subscribeCalls.incrementAndGet();
            return new ImmediateToken();
        }

        @Override
        public IMqttToken disconnect() {
            connected = false;
            return new ImmediateToken();
        }

        @Override
        public void setCallback(MqttCallback callback) {
            this.callback = callback;
        }

        int connectCalls() {
            return connectCalls.get();
        }

        int publishCalls() {
            return publishCalls.get();
        }

        int subscribeCalls() {
            return subscribeCalls.get();
        }

        void blockConnect() {
            this.blockConnect = true;
        }

        void releaseConnect() {
            this.blockConnect = false;
            releaseConnect.countDown();
        }

        boolean awaitConnectInvocation() {
            try {
                return connectInvoked.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    private static final class ImmediateToken extends MqttToken {

        private final int messageId;

        private ImmediateToken() {
            this(0);
        }

        private ImmediateToken(int messageId) {
            this.messageId = messageId;
        }

        @Override
        public void waitForCompletion() {
        }

        @Override
        public int getMessageId() {
            return messageId;
        }
    }

    private record ConcurrentExecution(ExecutorService executorService, List<Future<?>> futures) {

        private void await() throws Exception {
            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
        }

        private void close() throws InterruptedException {
            executorService.shutdown();
            assertThat(executorService.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }
}
