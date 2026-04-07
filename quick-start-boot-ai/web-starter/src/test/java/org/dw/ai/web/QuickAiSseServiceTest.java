package org.dw.ai.web;

import java.util.Map;
import java.util.function.Consumer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.port.AgentEventSubscriptionRegistry;
import org.dw.ai.web.config.QuickAiWebProperties;
import org.dw.ai.web.dto.AgentRunRequest;
import org.dw.ai.web.service.QuickAiSseService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * SSE 服务监听释放测试。
 */
class QuickAiSseServiceTest {

    private final ExecutorService executorService = Executors.newSingleThreadExecutor();

    @AfterEach
    void tearDown() {
        this.executorService.shutdownNow();
    }

    @Test
    void shouldCloseDynamicListenerWhenEmitterCompletesEarly() throws Exception {
        CountDownLatch listenerRegistered = new CountDownLatch(1);
        CountDownLatch gatewayRelease = new CountDownLatch(1);
        AtomicInteger closeCount = new AtomicInteger();
        AgentGateway agentGateway = mock(AgentGateway.class);
        when(agentGateway.start(any())).thenAnswer(invocation -> {
            gatewayRelease.await(5, TimeUnit.SECONDS);
            return new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ok", null, null);
        });
        AgentEventSubscriptionRegistry registry = (filter, listener) -> {
            listenerRegistered.countDown();
            return () -> closeCount.incrementAndGet();
        };
        QuickAiWebProperties properties = new QuickAiWebProperties();
        TestSseEmitter emitter = new TestSseEmitter();
        QuickAiSseService service = new TestableQuickAiSseService(agentGateway, this.executorService, properties, registry, emitter);

        service.startStream(
                new AgentRunRequest("wf-1", "u1", "s1", "hello", Map.of()));

        assertThat(listenerRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        emitter.fireCompletion();
        assertThat(waitUntil(closeCount, 1, 3)).isTrue();

        gatewayRelease.countDown();
        assertThat(closeCount.get()).isEqualTo(1);
    }

    private boolean waitUntil(AtomicInteger atomicInteger, int expected, int seconds) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (System.nanoTime() < deadline) {
            if (atomicInteger.get() == expected) {
                return true;
            }
            TimeUnit.MILLISECONDS.sleep(20);
        }
        return atomicInteger.get() == expected;
    }

    static class TestableQuickAiSseService extends QuickAiSseService {

        private final TestSseEmitter emitter;

        TestableQuickAiSseService(AgentGateway agentGateway,
                                  ExecutorService quickAiWebSseExecutor,
                                  QuickAiWebProperties properties,
                                  AgentEventSubscriptionRegistry eventSubscriptionRegistry,
                                  TestSseEmitter emitter) {
            super(agentGateway, quickAiWebSseExecutor, properties, eventSubscriptionRegistry);
            this.emitter = emitter;
        }

        @Override
        protected org.springframework.web.servlet.mvc.method.annotation.SseEmitter newEmitter() {
            return this.emitter;
        }
    }

    static class TestSseEmitter extends org.springframework.web.servlet.mvc.method.annotation.SseEmitter {

        private Runnable completionCallback;

        private Runnable timeoutCallback;

        private Consumer<Throwable> errorCallback;

        @Override
        public synchronized void onCompletion(Runnable callback) {
            this.completionCallback = callback;
        }

        @Override
        public synchronized void onTimeout(Runnable callback) {
            this.timeoutCallback = callback;
        }

        @Override
        public synchronized void onError(Consumer<Throwable> callback) {
            this.errorCallback = callback;
        }

        void fireCompletion() {
            if (this.completionCallback != null) {
                this.completionCallback.run();
            }
        }

        void fireTimeout() {
            if (this.timeoutCallback != null) {
                this.timeoutCallback.run();
            }
        }

        void fireError(Throwable throwable) {
            if (this.errorCallback != null) {
                this.errorCallback.accept(throwable);
            }
        }
    }

}
