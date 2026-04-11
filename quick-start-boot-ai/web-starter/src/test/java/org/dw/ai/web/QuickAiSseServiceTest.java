package org.dw.ai.web;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Consumer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.port.AgentStreamListener;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.dw.ai.web.config.QuickAiWebProperties;
import org.dw.ai.web.dto.AgentSseEvent;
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
            return new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ok", null, null, null);
        });
        AgentStreamSubscriptionRegistry registry = (filter, listener) -> {
            listenerRegistered.countDown();
            return () -> closeCount.incrementAndGet();
        };
        QuickAiWebProperties properties = new QuickAiWebProperties();
        RecordingSseEmitter emitter = new RecordingSseEmitter();
        QuickAiSseService service = new TestableQuickAiSseService(agentGateway, this.executorService, properties, registry, emitter);

        service.startStream(
                new AgentRunRequest("wf-1", "u1", "s1", "hello", Map.of()));

        assertThat(listenerRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(emitter.completionHookRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        emitter.fireCompletion();
        assertThat(waitUntil(closeCount, 1, 3)).isTrue();

        gatewayRelease.countDown();
        assertThat(closeCount.get()).isEqualTo(1);
    }

    @Test
    void shouldEmitTokenWhenModelTextDeltaReceived() throws Exception {
        CountDownLatch listenerRegistered = new CountDownLatch(1);
        CountDownLatch requestCaptured = new CountDownLatch(1);
        CountDownLatch gatewayRelease = new CountDownLatch(1);
        AtomicReference<AgentRequest> capturedRequest = new AtomicReference<>();
        AgentGateway agentGateway = mock(AgentGateway.class);
        when(agentGateway.start(any())).thenAnswer(invocation -> {
            AgentRequest request = invocation.getArgument(0);
            capturedRequest.set(request);
            requestCaptured.countDown();
            gatewayRelease.await(5, TimeUnit.SECONDS);
            // 如果这里回放 outputText 作为 token，则会导致 token 事件被“伪造”重复发送。
            return new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "fake-token", null, null, null);
        });
        CapturingAgentStreamRegistry registry = new CapturingAgentStreamRegistry(listenerRegistered);
        QuickAiWebProperties properties = new QuickAiWebProperties();
        RecordingSseEmitter emitter = new RecordingSseEmitter();
        QuickAiSseService service = new TestableQuickAiSseService(agentGateway, this.executorService, properties, registry, emitter);

        service.startStream(new AgentRunRequest("wf-1", "u1", "s1", "hello", Map.of()));

        assertThat(listenerRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(requestCaptured.await(3, TimeUnit.SECONDS)).isTrue();
        String runId = String.valueOf(capturedRequest.get().attributes().get(AgentRequestMetadataKeys.INTERNAL_RUN_ID));
        registry.publish(new AgentStreamEvent(
                "evt-1",
                runId,
                "wf-1",
                "agent-main",
                null,
                "agent-main",
                "node-1",
                "stream-1",
                null,
                1L,
                AgentStreamEventType.MODEL_TEXT_DELTA,
                AgentStreamPayloadType.TEXT_DELTA,
                Map.of("text", "he"),
                LocalDateTime.now()));

        assertThat(waitUntil(emitter.sentCount, 1, 3)).isTrue();
        assertThat(emitter.sentEvents.stream()
                .filter(event -> "token".equals(event.type()))
                .toList())
                .containsExactly(new AgentSseEvent("token", "he"));

        gatewayRelease.countDown();
        TimeUnit.MILLISECONDS.sleep(150);
        assertThat(emitter.sentEvents.stream().anyMatch(event -> "final_message".equals(event.type()))).isFalse();
        emitter.fireCompletion();
    }

    @Test
    void shouldEmitWhitespaceTokenWhenModelTextDeltaIsBlankButNotEmpty() throws Exception {
        CountDownLatch listenerRegistered = new CountDownLatch(1);
        CountDownLatch requestCaptured = new CountDownLatch(1);
        CountDownLatch gatewayRelease = new CountDownLatch(1);
        AtomicReference<AgentRequest> capturedRequest = new AtomicReference<>();
        AgentGateway agentGateway = mock(AgentGateway.class);
        when(agentGateway.start(any())).thenAnswer(invocation -> {
            AgentRequest request = invocation.getArgument(0);
            capturedRequest.set(request);
            requestCaptured.countDown();
            gatewayRelease.await(5, TimeUnit.SECONDS);
            return new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ignored", null, null, null);
        });
        CapturingAgentStreamRegistry registry = new CapturingAgentStreamRegistry(listenerRegistered);
        QuickAiWebProperties properties = new QuickAiWebProperties();
        RecordingSseEmitter emitter = new RecordingSseEmitter();
        QuickAiSseService service = new TestableQuickAiSseService(agentGateway, this.executorService, properties, registry, emitter);

        service.startStream(new AgentRunRequest("wf-1", "u1", "s1", "hello", Map.of()));

        assertThat(listenerRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(requestCaptured.await(3, TimeUnit.SECONDS)).isTrue();
        String runId = String.valueOf(capturedRequest.get().attributes().get(AgentRequestMetadataKeys.INTERNAL_RUN_ID));

        // 空格增量应被透传，不能被 isBlank() 过滤掉。
        registry.publish(new AgentStreamEvent(
                "evt-1",
                runId,
                "wf-1",
                "agent-main",
                null,
                "agent-main",
                "node-1",
                "stream-1",
                null,
                1L,
                AgentStreamEventType.MODEL_TEXT_DELTA,
                AgentStreamPayloadType.TEXT_DELTA,
                Map.of("text", " "),
                LocalDateTime.now()));

        // 换行增量同样需要透传，否则前端逐字渲染会丢失格式。
        registry.publish(new AgentStreamEvent(
                "evt-2",
                runId,
                "wf-1",
                "agent-main",
                null,
                "agent-main",
                "node-1",
                "stream-1",
                null,
                2L,
                AgentStreamEventType.MODEL_TEXT_DELTA,
                AgentStreamPayloadType.TEXT_DELTA,
                Map.of("text", "\n"),
                LocalDateTime.now()));

        assertThat(waitUntil(emitter.sentCount, 2, 3)).isTrue();
        assertThat(emitter.sentEvents.stream()
                .filter(event -> "token".equals(event.type()))
                .toList())
                .containsExactly(
                        new AgentSseEvent("token", " "),
                        new AgentSseEvent("token", "\n"));

        gatewayRelease.countDown();
        TimeUnit.MILLISECONDS.sleep(150);
        assertThat(emitter.sentEvents.stream().anyMatch(event -> "final_message".equals(event.type()))).isFalse();
        emitter.fireCompletion();
    }

    @Test
    void shouldEmitFinalMessageWhenMessageCompletedReceived() throws Exception {
        CountDownLatch listenerRegistered = new CountDownLatch(1);
        CountDownLatch requestCaptured = new CountDownLatch(1);
        CountDownLatch gatewayRelease = new CountDownLatch(1);
        AtomicInteger closeCount = new AtomicInteger();
        AtomicReference<AgentRequest> capturedRequest = new AtomicReference<>();
        AgentGateway agentGateway = mock(AgentGateway.class);
        when(agentGateway.start(any())).thenAnswer(invocation -> {
            AgentRequest request = invocation.getArgument(0);
            capturedRequest.set(request);
            requestCaptured.countDown();
            gatewayRelease.await(5, TimeUnit.SECONDS);
            return new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ignored", null, null, null);
        });
        CapturingAgentStreamRegistry registry = new CapturingAgentStreamRegistry(listenerRegistered, closeCount);
        QuickAiWebProperties properties = new QuickAiWebProperties();
        RecordingSseEmitter emitter = new RecordingSseEmitter();
        QuickAiSseService service = new TestableQuickAiSseService(agentGateway, this.executorService, properties, registry, emitter);

        service.startStream(new AgentRunRequest("wf-1", "u1", "s1", "hello", Map.of()));

        assertThat(listenerRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(requestCaptured.await(3, TimeUnit.SECONDS)).isTrue();
        String runId = String.valueOf(capturedRequest.get().attributes().get(AgentRequestMetadataKeys.INTERNAL_RUN_ID));
        AgentResponse finalPayload = new AgentResponse(runId, "wf-1", AgentRunStatus.COMPLETED, null, "ok", null, null, null);
        registry.publish(new AgentStreamEvent(
                "evt-2",
                runId,
                "wf-1",
                "agent-main",
                null,
                "agent-main",
                "node-1",
                "stream-1",
                null,
                2L,
                AgentStreamEventType.MESSAGE_COMPLETED,
                AgentStreamPayloadType.MESSAGE,
                finalPayload,
                LocalDateTime.now()));

        assertThat(waitUntil(emitter.sentCount, 1, 3)).isTrue();
        assertThat(emitter.sentEvents.stream()
                .filter(event -> "final_message".equals(event.type()))
                .toList())
                .containsExactly(new AgentSseEvent("final_message", finalPayload));
        assertThat(waitUntil(closeCount, 1, 3)).isTrue();

        gatewayRelease.countDown();
    }

    @Test
    void shouldNotEmitFinalMessageFromSyncResponseWhenNoMessageCompleted() throws Exception {
        CountDownLatch listenerRegistered = new CountDownLatch(1);
        CountDownLatch gatewayRelease = new CountDownLatch(1);
        AgentGateway agentGateway = mock(AgentGateway.class);
        when(agentGateway.start(any())).thenAnswer(invocation -> {
            gatewayRelease.await(5, TimeUnit.SECONDS);
            // 即使同步响应有 outputText，也不允许生成 final_message。
            return new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "should-not-appear", null, null, null);
        });
        AgentStreamSubscriptionRegistry registry = (filter, listener) -> {
            listenerRegistered.countDown();
            return () -> {
            };
        };
        QuickAiWebProperties properties = new QuickAiWebProperties();
        RecordingSseEmitter emitter = new RecordingSseEmitter();
        QuickAiSseService service = new TestableQuickAiSseService(agentGateway, this.executorService, properties, registry, emitter);

        service.startStream(new AgentRunRequest("wf-1", "u1", "s1", "hello", Map.of()));

        assertThat(listenerRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        gatewayRelease.countDown();
        TimeUnit.MILLISECONDS.sleep(200);

        assertThat(emitter.sentEvents.stream().anyMatch(event -> "final_message".equals(event.type()))).isFalse();
        emitter.fireCompletion();
    }

    @Test
    void shouldEmitChildRunEventWhenChildLifecycleEventReceived() throws Exception {
        CountDownLatch listenerRegistered = new CountDownLatch(1);
        CountDownLatch requestCaptured = new CountDownLatch(1);
        CountDownLatch gatewayRelease = new CountDownLatch(1);
        AtomicReference<AgentRequest> capturedRequest = new AtomicReference<>();
        AgentGateway agentGateway = mock(AgentGateway.class);
        when(agentGateway.start(any())).thenAnswer(invocation -> {
            AgentRequest request = invocation.getArgument(0);
            capturedRequest.set(request);
            requestCaptured.countDown();
            gatewayRelease.await(5, TimeUnit.SECONDS);
            return new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ignored", null, null, null);
        });
        CapturingAgentStreamRegistry registry = new CapturingAgentStreamRegistry(listenerRegistered);
        QuickAiWebProperties properties = new QuickAiWebProperties();
        RecordingSseEmitter emitter = new RecordingSseEmitter();
        QuickAiSseService service = new TestableQuickAiSseService(agentGateway, this.executorService, properties, registry, emitter);

        service.startStream(new AgentRunRequest("wf-1", "u1", "s1", "hello", Map.of()));

        assertThat(listenerRegistered.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(requestCaptured.await(3, TimeUnit.SECONDS)).isTrue();
        String runId = String.valueOf(capturedRequest.get().attributes().get(AgentRequestMetadataKeys.INTERNAL_RUN_ID));
        Map<String, Object> payload = Map.of(
                "parentRunId", runId,
                "childRunId", "child-run-1",
                "dispatchNodeId", "routerDispatchCmp");

        registry.publish(new AgentStreamEvent(
                "evt-child",
                runId,
                "wf-1",
                "agent-main",
                null,
                "agent-main",
                "routerDispatchCmp",
                "stream-child",
                null,
                3L,
                AgentStreamEventType.AGENT_SPAWNED,
                AgentStreamPayloadType.STATUS,
                payload,
                LocalDateTime.now()));

        assertThat(waitUntil(emitter.sentCount, 1, 3)).isTrue();
        assertThat(emitter.sentEvents.stream()
                .filter(event -> "child_run".equals(event.type()))
                .toList())
                .containsExactly(new AgentSseEvent("child_run", payload));

        gatewayRelease.countDown();
        emitter.fireCompletion();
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

        private final RecordingSseEmitter emitter;

        TestableQuickAiSseService(AgentGateway agentGateway,
                                  ExecutorService quickAiWebSseExecutor,
                                  QuickAiWebProperties properties,
                                  AgentStreamSubscriptionRegistry eventSubscriptionRegistry,
                                  RecordingSseEmitter emitter) {
            super(agentGateway, quickAiWebSseExecutor, properties, eventSubscriptionRegistry);
            this.emitter = emitter;
        }

        @Override
        protected org.springframework.web.servlet.mvc.method.annotation.SseEmitter newEmitter() {
            return this.emitter;
        }
    }

    static class CapturingAgentStreamRegistry implements AgentStreamSubscriptionRegistry {

        private final CountDownLatch listenerRegistered;

        private final AtomicInteger closeCount;

        private Predicate<AgentStreamEvent> filter;

        private AgentStreamListener listener;

        CapturingAgentStreamRegistry(CountDownLatch listenerRegistered) {
            this(listenerRegistered, new AtomicInteger());
        }

        CapturingAgentStreamRegistry(CountDownLatch listenerRegistered, AtomicInteger closeCount) {
            this.listenerRegistered = listenerRegistered;
            this.closeCount = closeCount;
        }

        @Override
        public AutoCloseable registerListener(Predicate<AgentStreamEvent> filter, AgentStreamListener listener) {
            this.filter = filter;
            this.listener = listener;
            this.listenerRegistered.countDown();
            return () -> this.closeCount.incrementAndGet();
        }

        void publish(AgentStreamEvent event) {
            if (this.filter != null && this.listener != null && this.filter.test(event)) {
                this.listener.onEvent(event);
            }
        }
    }

    static class RecordingSseEmitter extends org.springframework.web.servlet.mvc.method.annotation.SseEmitter {

        private final List<AgentSseEvent> sentEvents = new ArrayList<>();

        private final AtomicInteger sentCount = new AtomicInteger();

        private final CountDownLatch completionHookRegistered = new CountDownLatch(1);

        private Runnable completionCallback;

        private Runnable timeoutCallback;

        private Consumer<Throwable> errorCallback;

        @Override
        public synchronized void send(SseEventBuilder builder) {
            for (AgentSseEvent event : extractAgentSseEvents(builder)) {
                this.sentEvents.add(event);
                this.sentCount.incrementAndGet();
            }
        }

        @Override
        public synchronized void onCompletion(Runnable callback) {
            this.completionCallback = callback;
            this.completionHookRegistered.countDown();
        }

        @Override
        public synchronized void onTimeout(Runnable callback) {
            this.timeoutCallback = callback;
        }

        @Override
        public synchronized void onError(Consumer<Throwable> callback) {
            this.errorCallback = callback;
        }

        @Override
        public synchronized void complete() {
            fireCompletion();
        }

        @Override
        public synchronized void completeWithError(Throwable ex) {
            fireError(ex);
            fireCompletion();
        }

        private List<AgentSseEvent> extractAgentSseEvents(SseEventBuilder builder) {
            if (builder == null) {
                return List.of();
            }
            List<AgentSseEvent> extracted = new ArrayList<>();
            collectAgentSseEvents(builder, 0, new java.util.IdentityHashMap<>(), extracted);
            return extracted;
        }

        private void collectAgentSseEvents(Object root,
                                           int depth,
                                           java.util.IdentityHashMap<Object, Boolean> visited,
                                           List<AgentSseEvent> out) {
            if (root == null || depth > 6) {
                return;
            }
            if (root instanceof AgentSseEvent event) {
                out.add(event);
                return;
            }
            if (visited.put(root, Boolean.TRUE) != null) {
                return;
            }
            if (root instanceof Iterable<?> iterable) {
                for (Object item : iterable) {
                    collectAgentSseEvents(item, depth + 1, visited, out);
                }
                return;
            }
            if (root instanceof Map<?, ?> map) {
                for (Object item : map.values()) {
                    collectAgentSseEvents(item, depth + 1, visited, out);
                }
                return;
            }
            Class<?> type = root.getClass();
            if (type.isArray()) {
                int len = java.lang.reflect.Array.getLength(root);
                for (int i = 0; i < len; i++) {
                    collectAgentSseEvents(java.lang.reflect.Array.get(root, i), depth + 1, visited, out);
                }
                return;
            }
            String name = type.getName();
            if (name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk.")) {
                return;
            }
            Class<?> current = type;
            while (current != null && current != Object.class) {
                for (java.lang.reflect.Field field : current.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    field.setAccessible(true);
                    try {
                        collectAgentSseEvents(field.get(root), depth + 1, visited, out);
                    } catch (Exception ignored) {
                        // 忽略字段读取失败，避免影响测试主流程。
                    }
                }
                current = current.getSuperclass();
            }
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
