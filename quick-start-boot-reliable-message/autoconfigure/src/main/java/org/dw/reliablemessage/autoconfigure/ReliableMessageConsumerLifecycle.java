package org.dw.reliablemessage.autoconfigure;

import org.dw.reliablemessage.core.consumer.ConsumerRuntimeOrchestrator;
import org.springframework.context.SmartLifecycle;

/**
 * 消费者生命周期。
 */
public class ReliableMessageConsumerLifecycle implements SmartLifecycle {

    private final ReliableMessageListenerRegistrar listenerRegistrar;
    private final ConsumerRuntimeOrchestrator consumerRuntimeOrchestrator;
    private final ReliableMessageProperties properties;

    public ReliableMessageConsumerLifecycle(ReliableMessageListenerRegistrar listenerRegistrar,
                                            ConsumerRuntimeOrchestrator consumerRuntimeOrchestrator,
                                            ReliableMessageProperties properties) {
        this.listenerRegistrar = listenerRegistrar;
        this.consumerRuntimeOrchestrator = consumerRuntimeOrchestrator;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        if (listenerRegistrar.getListenerRegistry().size() == 0) {
            return;
        }
        consumerRuntimeOrchestrator.start(listenerRegistrar.getListenerRegistry());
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
}
