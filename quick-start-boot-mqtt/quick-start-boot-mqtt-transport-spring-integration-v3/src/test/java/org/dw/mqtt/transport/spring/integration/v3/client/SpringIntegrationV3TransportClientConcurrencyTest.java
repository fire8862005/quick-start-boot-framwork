package org.dw.mqtt.transport.spring.integration.v3.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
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
import org.dw.mqtt.support.MqttExceptionTranslator;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.junit.jupiter.api.Test;
import org.springframework.integration.mqtt.core.Mqttv3ClientManager;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.Message;

class SpringIntegrationV3TransportClientConcurrencyTest {

    @Test
    void shouldStartOutboundOnlyOnceWhenPublishingConcurrently() throws Exception {
        TestOutboundHandler outboundHandler = new TestOutboundHandler("outbound-v3");
        outboundHandler.blockStart();
        PahoV3MqttTransportClient transportClient = new PahoV3MqttTransportClient(
                outboundOnlyProperties(),
                null,
                outboundHandler,
                failFastTranslator());

        ConcurrentExecution execution = runConcurrently(8, () -> transportClient.publish(sampleEnvelope("device/test/out")));
        try {
            assertThat(outboundHandler.awaitStartInvocation()).isTrue();
            assertThat(waitForCalls(outboundHandler::startCalls, 1)).isTrue();
            outboundHandler.releaseStart();
            execution.await();
        } finally {
            execution.close();
        }

        assertThat(outboundHandler.startCalls()).isEqualTo(1);
        assertThat(outboundHandler.publishCalls()).isEqualTo(8);
        assertThat(transportClient.isConnected()).isTrue();
    }

    @Test
    void shouldAddTopicOnlyOnceWhenSubscribingSameTopicConcurrently() throws Exception {
        TestInboundAdapter inboundAdapter = new TestInboundAdapter("inbound-v3");
        inboundAdapter.start();
        inboundAdapter.blockAddTopic();
        PahoV3MqttTransportClient transportClient = new PahoV3MqttTransportClient(
                inboundOnlyProperties(),
                inboundAdapter,
                null,
                failFastTranslator());

        ConcurrentExecution execution = runConcurrently(8,
                () -> transportClient.subscribe(List.of(new SubscriptionSpec("device/+/up", 1))));
        try {
            assertThat(inboundAdapter.awaitAddTopicInvocation()).isTrue();
            assertThat(waitForCalls(inboundAdapter::addTopicCalls, 1)).isTrue();
            inboundAdapter.releaseAddTopic();
            execution.await();
        } finally {
            execution.close();
        }

        assertThat(inboundAdapter.addTopicCalls()).isEqualTo(1);
        assertThat(Arrays.asList(inboundAdapter.getTopic())).contains("device/+/up");
    }

    @Test
    void shouldRemoveTopicOnlyOnceWhenUnsubscribingConcurrently() throws Exception {
        TestInboundAdapter inboundAdapter = new TestInboundAdapter("unsubscribe-v3");
        inboundAdapter.start();
        inboundAdapter.seedTopic("device/+/up");
        PahoV3MqttTransportClient transportClient = new PahoV3MqttTransportClient(
                inboundOnlyProperties(),
                inboundAdapter,
                null,
                failFastTranslator());
        transportClient.subscribe(List.of(new SubscriptionSpec("device/+/up", 1)));

        inboundAdapter.blockRemoveTopic();
        ConcurrentExecution execution = runConcurrently(8, () -> transportClient.unsubscribe("device/+/up"));
        try {
            assertThat(inboundAdapter.awaitRemoveTopicInvocation()).isTrue();
            assertThat(waitForCalls(inboundAdapter::removeTopicCalls, 1)).isTrue();
            inboundAdapter.releaseRemoveTopic();
            execution.await();
        } finally {
            execution.close();
        }

        assertThat(inboundAdapter.removeTopicCalls()).isEqualTo(1);
        assertThat(Arrays.asList(inboundAdapter.getTopic())).doesNotContain("device/+/up");
    }

    private static MqttModuleProperties outboundOnlyProperties() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setEnabled(false);
        properties.getOutbound().setEnabled(true);
        properties.getOutbound().setClientId("test-outbound-v3");
        return properties;
    }

    private static MqttModuleProperties inboundOnlyProperties() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setEnabled(true);
        properties.getInbound().setClientId("test-inbound-v3");
        properties.getOutbound().setEnabled(false);
        return properties;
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

    private static final class TestInboundAdapter extends MqttPahoMessageDrivenChannelAdapter {

        private final AtomicInteger addTopicCalls = new AtomicInteger();
        private final AtomicInteger removeTopicCalls = new AtomicInteger();
        private final CountDownLatch addTopicInvoked = new CountDownLatch(1);
        private final CountDownLatch removeTopicInvoked = new CountDownLatch(1);
        private final CountDownLatch releaseAddTopic = new CountDownLatch(1);
        private final CountDownLatch releaseRemoveTopic = new CountDownLatch(1);
        private final CopyOnWriteArrayList<String> topics = new CopyOnWriteArrayList<>();
        private volatile boolean blockAddTopic;
        private volatile boolean blockRemoveTopic;

        private TestInboundAdapter(String clientId) {
            super(new StubMqttv3ClientManager(clientId), new String[0]);
        }

        @Override
        protected void doStart() {
        }

        @Override
        protected void doStop() {
        }

        @Override
        public String[] getTopic() {
            return topics.toArray(String[]::new);
        }

        @Override
        public void addTopic(String topic, int qos) {
            addTopicCalls.incrementAndGet();
            addTopicInvoked.countDown();
            if (blockAddTopic) {
                await(releaseAddTopic);
            }
            if (!topics.contains(topic)) {
                topics.add(topic);
            }
        }

        @Override
        public void removeTopic(String... topicValues) {
            removeTopicCalls.incrementAndGet();
            removeTopicInvoked.countDown();
            if (blockRemoveTopic) {
                await(releaseRemoveTopic);
            }
            for (String topic : topicValues) {
                topics.remove(topic);
            }
        }

        void seedTopic(String topic) {
            if (!topics.contains(topic)) {
                topics.add(topic);
            }
        }

        int addTopicCalls() {
            return addTopicCalls.get();
        }

        int removeTopicCalls() {
            return removeTopicCalls.get();
        }

        void blockAddTopic() {
            this.blockAddTopic = true;
        }

        void releaseAddTopic() {
            this.blockAddTopic = false;
            releaseAddTopic.countDown();
        }

        void blockRemoveTopic() {
            this.blockRemoveTopic = true;
        }

        void releaseRemoveTopic() {
            this.blockRemoveTopic = false;
            releaseRemoveTopic.countDown();
        }

        boolean awaitAddTopicInvocation() {
            try {
                return addTopicInvoked.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }

        boolean awaitRemoveTopicInvocation() {
            try {
                return removeTopicInvoked.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    private static final class TestOutboundHandler extends MqttPahoMessageHandler {

        private final AtomicInteger startCalls = new AtomicInteger();
        private final AtomicInteger publishCalls = new AtomicInteger();
        private final CountDownLatch startInvoked = new CountDownLatch(1);
        private final CountDownLatch releaseStart = new CountDownLatch(1);
        private volatile boolean blockStart;

        private TestOutboundHandler(String clientId) {
            super(new StubMqttv3ClientManager(clientId));
            DefaultPahoMessageConverter converter = new DefaultPahoMessageConverter();
            converter.setPayloadAsBytes(true);
            setConverter(converter);
        }

        @Override
        protected void doStart() {
            startCalls.incrementAndGet();
            startInvoked.countDown();
            if (blockStart) {
                await(releaseStart);
            }
        }

        @Override
        protected void doStop() {
        }

        @Override
        protected void publish(String topic, Object payload, Message<?> message) {
            publishCalls.incrementAndGet();
        }

        int startCalls() {
            return startCalls.get();
        }

        int publishCalls() {
            return publishCalls.get();
        }

        void blockStart() {
            this.blockStart = true;
        }

        void releaseStart() {
            this.blockStart = false;
            releaseStart.countDown();
        }

        boolean awaitStartInvocation() {
            try {
                return startInvoked.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    /**
     * 轻量 client manager，只提供最小构造参数，避免测试触发真实 MQTT 连接。
     */
    private static final class StubMqttv3ClientManager extends Mqttv3ClientManager {

        private StubMqttv3ClientManager(String clientId) {
            super(connectionOptions(), clientId);
        }

        private static MqttConnectOptions connectionOptions() {
            MqttConnectOptions options = new MqttConnectOptions();
            options.setServerURIs(new String[]{"tcp://stub:1883"});
            options.setAutomaticReconnect(true);
            return options;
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
