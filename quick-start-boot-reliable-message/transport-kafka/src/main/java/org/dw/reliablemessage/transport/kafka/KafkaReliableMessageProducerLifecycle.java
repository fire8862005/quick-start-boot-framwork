package org.dw.reliablemessage.transport.kafka;

import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Kafka 生产者生命周期。
 */
public class KafkaReliableMessageProducerLifecycle implements SmartLifecycle {

    private final KafkaTemplate<String, String> kafkaTemplate;

    private volatile boolean running;

    public KafkaReliableMessageProducerLifecycle(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public synchronized void start() {
        running = true;
    }

    @Override
    public synchronized void stop() {
        if (!running) {
            return;
        }
        kafkaTemplate.flush();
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
