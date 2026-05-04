package org.dw.reliablemessage.autoconfigure;

import java.util.stream.Collectors;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.springframework.context.SmartLifecycle;

/**
 * 消费者生命周期。
 */
public class ReliableMessageConsumerLifecycle implements SmartLifecycle {

    private static final Log LOGGER = LogFactory.getLog(ReliableMessageConsumerLifecycle.class);

    private final ReliableMessageListenerRegistrar listenerRegistrar;
    private final ConsumerRuntimeOrchestrator consumerRuntimeOrchestrator;
    private final ReliableMessageProperties properties;
    private volatile boolean parkOpsNoticeLogged;
    private volatile boolean retryNoopNoticeLogged;

    public ReliableMessageConsumerLifecycle(ReliableMessageListenerRegistrar listenerRegistrar,
                                            ConsumerRuntimeOrchestrator consumerRuntimeOrchestrator,
                                            ReliableMessageProperties properties) {
        this.listenerRegistrar = listenerRegistrar;
        this.consumerRuntimeOrchestrator = consumerRuntimeOrchestrator;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        ListenerRegistry listenerRegistry = listenerRegistrar.getListenerRegistry();
        warnIfParkAndAdvanceNeedsOpsEndpoint(listenerRegistry);
        warnIfRetryOptionsWillNotTakeEffect(listenerRegistry);
        consumerRuntimeOrchestrator.start(listenerRegistry);
    }

    @Override
    public synchronized void stop() {
        consumerRuntimeOrchestrator.stop();
    }

    @Override
    public boolean isRunning() {
        return consumerRuntimeOrchestrator.isRunning();
    }

    @Override
    public boolean isAutoStartup() {
        return properties.getConsumer().isAutoStartup();
    }

    @Override
    public int getPhase() {
        return 2000;
    }

    private void warnIfParkAndAdvanceNeedsOpsEndpoint(ListenerRegistry listenerRegistry) {
        if (parkOpsNoticeLogged || properties.getOps().isEnabled()) {
            return;
        }
        String parkListeners = listenerRegistry.listeners().stream()
                .filter(listener -> listener.definition().getFailurePolicy() == ConsumerFailurePolicy.PARK_AND_ADVANCE)
                .map(listener -> listener.definition().getId())
                .collect(Collectors.joining(","));
        if (parkListeners.isBlank()) {
            return;
        }
        parkOpsNoticeLogged = true;
        LOGGER.warn("检测到订阅启用了 PARK_AND_ADVANCE，但 quick.reliable-message.ops.enabled=false。"
                + "失败消息进入停车场后需要人工回放，请启用 quick.reliable-message.ops.enabled=true "
                + "并按需暴露 Actuator endpoint reliableMessageOps。"
                + "parkListeners=" + parkListeners
                + ", queryEndpoint=GET /actuator/reliableMessageOps/parked"
                + ", replayEndpoint=POST /actuator/reliableMessageOps/replayParked?parkedId=<parkedId>");
    }

    private void warnIfRetryOptionsWillNotTakeEffect(ListenerRegistry listenerRegistry) {
        if (retryNoopNoticeLogged) {
            return;
        }
        String listeners = listenerRegistry.listeners().stream()
                .filter(listener -> listener.definition().isRetryConfigured())
                .filter(listener -> !isRetryPolicy(listener.definition().getFailurePolicy()))
                .map(listener -> listener.definition().getId()
                        + "(failurePolicy=" + listener.definition().getFailurePolicy() + ")")
                .collect(Collectors.joining(","));
        if (listeners.isBlank()) {
            return;
        }
        retryNoopNoticeLogged = true;
        LOGGER.warn("检测到订阅配置了 retry，但 failure-policy 不是 RETRY_THEN_BLOCK 或 RETRY_THEN_PARK，"
                + "该 retry 配置不会生效。listeners=" + listeners);
    }

    private boolean isRetryPolicy(ConsumerFailurePolicy failurePolicy) {
        return failurePolicy == ConsumerFailurePolicy.RETRY_THEN_BLOCK
                || failurePolicy == ConsumerFailurePolicy.RETRY_THEN_PARK;
    }
}
