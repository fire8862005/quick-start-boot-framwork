package org.dw.reliablemessage.transport.pulsar;

import org.apache.pulsar.client.api.PulsarClient;
import org.springframework.context.SmartLifecycle;

/**
 * Pulsar producer 生命周期。
 * <p>
 * Pulsar 发送端没有像 KafkaTemplate 那样需要显式预热的 producer bean，
 * 这里主要用于和框架统一生命周期排序保持一致。
 */
public class PulsarReliableMessageProducerLifecycle implements SmartLifecycle {

    private final PulsarClient pulsarClient;
    private volatile boolean running;

    public PulsarReliableMessageProducerLifecycle(PulsarClient pulsarClient) {
        this.pulsarClient = pulsarClient;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        running = pulsarClient != null;
    }

    @Override
    public synchronized void stop() {
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return 1000;
    }
}
