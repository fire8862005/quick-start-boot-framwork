package org.dw.reliablemessage.core.consumer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageRecordFactory;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;

/**
 * 消费运行时生命周期管理器，负责 transport 容器、监听器快照和停机等待。
 */
final class ConsumerLifecycleManager {

    private final MessageTransportConsumerBinder consumerBinder;

    private final ConsumerCommitLedger consumerCommitLedger;

    private final ConsumerOffsetStore consumerOffsetStore;

    private final boolean consumerInfrastructureAvailable;

    private final ReliableMessageRecordFactory recordFactory;

    private final long pollTimeoutMillis;

    private final long stopAwaitMillis;

    private final List<MessageTransportConsumerHandle> containers = new ArrayList<>();

    private final Set<CompletableFuture<?>> inFlightTasks = ConcurrentHashMap.newKeySet();

    private final Map<String, MessageTransportConsumerHandle> handlesByListenerId = new ConcurrentHashMap<>();

    private final Map<String, ListenerRuntimeState> runtimeStatesByListenerId = new ConcurrentHashMap<>();

    private final Map<String, RegisteredListener> listenersById = new ConcurrentHashMap<>();

    private MessageTransportBatchListener batchHandler;

    private ConsumerRetryProcessor retryProcessor;

    private volatile boolean running;

    ConsumerLifecycleManager(MessageTransportConsumerBinder consumerBinder, ConsumerCommitLedger consumerCommitLedger,
            ConsumerOffsetStore consumerOffsetStore, boolean consumerInfrastructureAvailable,
            ReliableMessageRecordFactory recordFactory, Duration defaultTimeout, long pollTimeoutMillis) {
        this.consumerBinder = consumerBinder;
        this.consumerCommitLedger = consumerCommitLedger;
        this.consumerOffsetStore = consumerOffsetStore;
        this.consumerInfrastructureAvailable = consumerInfrastructureAvailable;
        this.recordFactory = recordFactory;
        this.pollTimeoutMillis = pollTimeoutMillis;
        this.stopAwaitMillis = Math.max(defaultTimeout.toMillis(), TimeUnit.SECONDS.toMillis(10));
    }

    void configure(MessageTransportBatchListener batchHandler, ConsumerRetryProcessor retryProcessor) {
        this.batchHandler = batchHandler;
        this.retryProcessor = retryProcessor;
    }

    public synchronized void start(ListenerRegistry registry) {
        if (running) {
            return;
        }
        if (registry.listeners().isEmpty()) {
            throw new ReliableMessageConfigurationException("未检测到任何 reliable-message 监听器，当前实例无法启动消费链路。"
                    + "请至少声明一个 @ReliableMessageListener 或 ListenerDefinition；"
                    + "若当前实例无需消费，请移除 consumer starter 或关闭 quick.reliable-message.enabled");
        }
        assertConsumerInfrastructureAvailable(registry);
        List<RegisteredListener> listeners = registry.listeners();
        List<MessageTransportConsumerHandle> handles = consumerBinder.bind(registry, batchHandler,
                new ReliableConsumerRebalanceListener(consumerOffsetStore, consumerCommitLedger, recordFactory));
        if (handles.size() != listeners.size()) {
            throw new ReliableMessageConfigurationException("消费传输绑定器返回的 handle 数量与监听器数量不一致");
        }
        containers.addAll(handles);
        listenersById.clear();
        handlesByListenerId.clear();
        runtimeStatesByListenerId.clear();
        for (int index = 0; index < listeners.size(); index++) {
            RegisteredListener listener = listeners.get(index);
            listenersById.put(listener.definition().getId(), listener);
            handlesByListenerId.put(listener.definition().getId(), handles.get(index));
            runtimeStatesByListenerId.put(listener.definition().getId(),
                    new ListenerRuntimeState(listener.definition().getId()));
        }
        containers.forEach(MessageTransportConsumerHandle::start);
        retryProcessor.start(pollTimeoutMillis);
        running = !containers.isEmpty();
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        retryProcessor.stop();
        containers.forEach(MessageTransportConsumerHandle::stop);
        runtimeStatesByListenerId.values().forEach(ListenerRuntimeState::markStopped);
        waitForInFlightTasks();
        containers.clear();
        handlesByListenerId.clear();
        running = false;
    }

    public boolean isRunning() {
        return running && !containers.isEmpty()
                && containers.stream().allMatch(MessageTransportConsumerHandle::isRunning);
    }

    public int getInFlightTaskCount() {
        return inFlightTasks.size();
    }

    public synchronized ConsumerControlResult pauseListener(String listenerId) {
        MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
        if (handle == null) {
            return ConsumerControlResult.notFound("listener-not-found");
        }
        if (!handle.supportsPauseResume()) {
            return ConsumerControlResult.unsupported("listener-pause-resume-unsupported");
        }
        handle.pause();
        runtimeState(listenerId).markPaused(true);
        return ConsumerControlResult.ok("listener-paused");
    }

    public synchronized ConsumerControlResult resumeListener(String listenerId) {
        MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
        if (handle == null) {
            return ConsumerControlResult.notFound("listener-not-found");
        }
        if (!handle.supportsPauseResume()) {
            return ConsumerControlResult.unsupported("listener-pause-resume-unsupported");
        }
        handle.resume();
        runtimeState(listenerId).markPaused(false);
        return ConsumerControlResult.ok("listener-resumed");
    }

    public List<ListenerRuntimeSnapshot> listenerSnapshots() {
        List<ListenerRuntimeSnapshot> snapshots = new ArrayList<>();
        listenersById.values().forEach(listener -> {
            String listenerId = listener.definition().getId();
            MessageTransportConsumerHandle handle = handlesByListenerId.get(listenerId);
            ListenerRuntimeState state = runtimeStatesByListenerId.get(listenerId);
            if (state == null) {
                return;
            }
            snapshots.add(state.snapshot(handle != null && handle.isRunning(), handle != null && handle.isPaused()));
        });
        return snapshots;
    }

    public int getBlockedListenerCount() {
        return (int) runtimeStatesByListenerId.values()
            .stream()
            .filter(ListenerRuntimeState::isCurrentlyBlocked)
            .count();
    }

    public int getBlockedPartitionCount() {
        return runtimeStatesByListenerId.values().stream().mapToInt(ListenerRuntimeState::blockedPartitionCount).sum();
    }

    private void assertConsumerInfrastructureAvailable(ListenerRegistry registry) {
        if (consumerBinder == null) {
            throw new ReliableMessageConfigurationException(
                    "检测到 " + registry.size() + " 个监听器定义，但未检测到消费传输绑定器，请确认是否已接入 MQ consumer transport");
        }
        if (!consumerInfrastructureAvailable) {
            throw new ReliableMessageConfigurationException(
                    "检测到 " + registry.size() + " 个监听器定义，但未检测到消费状态存储，请确认 MongoDB 配置是否完整");
        }
    }

    private void waitForInFlightTasks() {
        CompletableFuture<?>[] futures = inFlightTasks.toArray(CompletableFuture[]::new);
        if (futures.length == 0) {
            return;
        }
        try {
            CompletableFuture.allOf(futures).get(stopAwaitMillis, TimeUnit.MILLISECONDS);
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
        catch (TimeoutException timeoutException) {
            // 停机时尽力等待在途业务线程完成，超时后交给上层统一关停。
        }
        catch (Exception ignored) {
        }
    }

    Map<String, RegisteredListener> registeredListeners() {
        return listenersById;
    }

    Map<String, MessageTransportConsumerHandle> consumerHandles() {
        return handlesByListenerId;
    }

    ListenerRuntimeState runtimeState(String listenerId) {
        return runtimeStatesByListenerId.computeIfAbsent(listenerId, ListenerRuntimeState::new);
    }

    void trackInFlight(CompletableFuture<?> future) {
        inFlightTasks.add(future);
    }

    void completeInFlight(CompletableFuture<?> future) {
        inFlightTasks.remove(future);
    }

}
