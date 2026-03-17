package org.dw.mqtt.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.model.MqttOutboundEnvelope;
import org.dw.mqtt.api.model.PublishResult;
import org.dw.mqtt.api.model.SubscriptionSpec;
import org.dw.mqtt.config.MqttModuleProperties;
import org.junit.jupiter.api.Test;

class MqttTransportLifecycleTest {

    @Test
    void shouldStartOnlyOnceWhenInvokedConcurrently() throws Exception {
        RecordingTransportClient transportClient = new RecordingTransportClient();
        transportClient.blockConnect();
        MqttTransportLifecycle lifecycle = new MqttTransportLifecycle(transportClient, sampleProperties());

        ConcurrentExecution execution = runConcurrently(lifecycle::start, lifecycle::start);
        try {
            assertThat(transportClient.awaitConnectInvocation()).isTrue();
            assertThat(waitForCalls(transportClient::connectCalls, 1)).isTrue();
            transportClient.releaseConnect();
            execution.await();
        } finally {
            execution.close();
        }

        assertThat(transportClient.connectCalls()).isEqualTo(1);
        assertThat(transportClient.subscribeCalls()).isEqualTo(1);
        assertThat(transportClient.lastSubscriptions()).containsExactly(new SubscriptionSpec("device/+/up", 1));
        assertThat(lifecycle.isRunning()).isTrue();
    }

    @Test
    void shouldStopOnlyOnceWhenInvokedConcurrently() throws Exception {
        RecordingTransportClient transportClient = new RecordingTransportClient();
        MqttTransportLifecycle lifecycle = new MqttTransportLifecycle(transportClient, sampleProperties());
        lifecycle.start();

        transportClient.blockDisconnect();
        ConcurrentExecution execution = runConcurrently(lifecycle::stop, lifecycle::stop);
        try {
            assertThat(transportClient.awaitDisconnectInvocation()).isTrue();
            assertThat(waitForCalls(transportClient::disconnectCalls, 1)).isTrue();
            transportClient.releaseDisconnect();
            execution.await();
        } finally {
            execution.close();
        }

        assertThat(transportClient.disconnectCalls()).isEqualTo(1);
        assertThat(lifecycle.isRunning()).isFalse();
    }

    private static MqttModuleProperties sampleProperties() {
        MqttModuleProperties properties = new MqttModuleProperties();
        properties.getInbound().setEnabled(true);
        properties.getInbound().setAutoStartup(true);
        MqttModuleProperties.Subscription subscription = new MqttModuleProperties.Subscription();
        subscription.setTopic("device/+/up");
        subscription.setQos(1);
        properties.getInbound().getSubscriptions().add(subscription);
        return properties;
    }

    private static ConcurrentExecution runConcurrently(Runnable first, Runnable second) {
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2);
        Future<?> firstFuture = executorService.submit(() -> {
            await(startSignal);
            first.run();
        });
        Future<?> secondFuture = executorService.submit(() -> {
            await(startSignal);
            second.run();
        });
        startSignal.countDown();
        return new ConcurrentExecution(executorService, List.of(firstFuture, secondFuture));
    }

    private static boolean waitForCalls(IntSupplier callsSupplier, int expected) {
        long deadline = System.currentTimeMillis() + TimeUnit.MILLISECONDS.toMillis(200);
        while (System.currentTimeMillis() < deadline) {
            if (callsSupplier.getAsInt() >= expected) {
                return true;
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return callsSupplier.getAsInt() >= expected;
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new AssertionError("等待并发测试起跑信号时被中断", interruptedException);
        }
    }

    /**
     * 通过阻塞 connect/disconnect 拉大竞争窗口，验证生命周期不会重复驱动底层客户端。
     */
    private static final class RecordingTransportClient implements MqttTransportClient {

        private final AtomicInteger connectCalls = new AtomicInteger();
        private final AtomicInteger disconnectCalls = new AtomicInteger();
        private final AtomicInteger subscribeCalls = new AtomicInteger();
        private final AtomicReference<List<SubscriptionSpec>> lastSubscriptions = new AtomicReference<>(List.of());
        private final CountDownLatch connectInvoked = new CountDownLatch(1);
        private final CountDownLatch disconnectInvoked = new CountDownLatch(1);
        private final CountDownLatch releaseConnect = new CountDownLatch(1);
        private final CountDownLatch releaseDisconnect = new CountDownLatch(1);
        private volatile boolean blockConnect;
        private volatile boolean blockDisconnect;

        @Override
        public void connect() {
            connectCalls.incrementAndGet();
            connectInvoked.countDown();
            if (blockConnect) {
                await(releaseConnect);
            }
        }

        @Override
        public void disconnect() {
            disconnectCalls.incrementAndGet();
            disconnectInvoked.countDown();
            if (blockDisconnect) {
                await(releaseDisconnect);
            }
        }

        @Override
        public PublishResult publish(MqttOutboundEnvelope envelope) {
            throw new UnsupportedOperationException("当前测试不会触发 publish");
        }

        @Override
        public void subscribe(Collection<SubscriptionSpec> subscriptions) {
            subscribeCalls.incrementAndGet();
            lastSubscriptions.set(List.copyOf(subscriptions));
        }

        @Override
        public void unsubscribe(String topic) {
            throw new UnsupportedOperationException("当前测试不会触发 unsubscribe");
        }

        @Override
        public boolean isConnected() {
            return connectCalls.get() > disconnectCalls.get();
        }

        int connectCalls() {
            return connectCalls.get();
        }

        int disconnectCalls() {
            return disconnectCalls.get();
        }

        int subscribeCalls() {
            return subscribeCalls.get();
        }

        List<SubscriptionSpec> lastSubscriptions() {
            return lastSubscriptions.get();
        }

        void blockConnect() {
            this.blockConnect = true;
        }

        void releaseConnect() {
            this.blockConnect = false;
            releaseConnect.countDown();
        }

        void blockDisconnect() {
            this.blockDisconnect = true;
        }

        void releaseDisconnect() {
            this.blockDisconnect = false;
            releaseDisconnect.countDown();
        }

        boolean awaitConnectInvocation() {
            try {
                return connectInvoked.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
        }

        boolean awaitDisconnectInvocation() {
            try {
                return disconnectInvoked.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return false;
            }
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
