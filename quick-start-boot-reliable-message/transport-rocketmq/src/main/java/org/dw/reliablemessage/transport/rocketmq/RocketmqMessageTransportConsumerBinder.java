package org.dw.reliablemessage.transport.rocketmq;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.rocketmq.client.AccessChannel;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.consumer.listener.MessageListenerOrderly;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;
import org.dw.reliablemessage.core.transport.TransportAcknowledgment;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.rocketmq.api.hook.RocketmqConsumerHook;
import org.dw.reliablemessage.rocketmq.api.spec.RocketmqDestination;

/**
 * RocketMQ 消费绑定器。
 */
public class RocketmqMessageTransportConsumerBinder implements MessageTransportConsumerBinder {

    private final RocketMQProperties rocketMQProperties;
    private final List<RocketmqConsumerHook> hooks;

    public RocketmqMessageTransportConsumerBinder(RocketMQProperties rocketMQProperties,
                                                  List<RocketmqConsumerHook> hooks) {
        this.rocketMQProperties = rocketMQProperties;
        this.hooks = hooks;
    }

    @Override
    public List<MessageTransportConsumerHandle> bind(ListenerRegistry registry,
                                                     MessageTransportBatchListener batchListener,
                                                     TransportConsumerRebalanceListener rebalanceListener) {
        List<MessageTransportConsumerHandle> handles = new ArrayList<>();
        for (RegisteredListener listener : registry.listeners()) {
            handles.add(new RocketmqMessageTransportConsumerHandle(listener, batchListener));
        }
        return handles;
    }

    private final class RocketmqMessageTransportConsumerHandle implements MessageTransportConsumerHandle {

        private final RegisteredListener listener;
        private final MessageTransportBatchListener batchListener;
        private final AtomicBoolean running = new AtomicBoolean(false);
        private final AtomicBoolean paused = new AtomicBoolean(false);
        private DefaultMQPushConsumer consumer;

        private RocketmqMessageTransportConsumerHandle(RegisteredListener listener,
                                                       MessageTransportBatchListener batchListener) {
            this.listener = listener;
            this.batchListener = batchListener;
        }

        @Override
        public synchronized void start() {
            if (running.get()) {
                return;
            }
            try {
                consumer = createConsumer(listener, batchListener);
                consumer.start();
                running.set(true);
                paused.set(false);
            } catch (Exception exception) {
                throw new ReliableMessageConfigurationException("RocketMQ consumer 启动失败", exception,
                        Map.of("listenerId", listener.definition().getId()));
            }
        }

        @Override
        public synchronized void stop() {
            running.set(false);
            paused.set(false);
            if (consumer != null) {
                consumer.shutdown();
                consumer = null;
            }
        }

        @Override
        public boolean isRunning() {
            return running.get();
        }

        @Override
        public synchronized void pause() {
            if (consumer == null || paused.get()) {
                return;
            }
            consumer.suspend();
            paused.set(true);
        }

        @Override
        public synchronized void resume() {
            if (consumer == null || !paused.get()) {
                return;
            }
            consumer.resume();
            paused.set(false);
        }

        @Override
        public boolean isPaused() {
            return paused.get();
        }
    }

    private DefaultMQPushConsumer createConsumer(RegisteredListener listener,
                                                 MessageTransportBatchListener batchListener) throws Exception {
        RocketmqDestination destination = RocketmqDestination.parse(listener.definition().getTopic());
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(listener.definition().getGroup());
        consumer.setNamesrvAddr(rocketMQProperties.getNameServer());
        if (rocketMQProperties.getAccessChannel() != null && !rocketMQProperties.getAccessChannel().isBlank()) {
            consumer.setAccessChannel(AccessChannel.valueOf(rocketMQProperties.getAccessChannel().trim()));
        }
        consumer.setConsumeThreadMin(Math.max(1, listener.definition().getConcurrency()));
        consumer.setConsumeThreadMax(Math.max(1, listener.definition().getConcurrency()));
        consumer.subscribe(destination.topic(), destination.selectorExpression());
        if (!destination.messageGroup().isBlank()) {
            // 有 messageGroup 时收敛为 orderly + 单条批次，避免 FIFO 语义在消费侧失效。
            consumer.setConsumeMessageBatchMaxSize(1);
            consumer.registerMessageListener((MessageListenerOrderly) (messages, context) -> {
                AtomicInteger ackIndex = new AtomicInteger(-1);
                batchListener.onBatch(listener, new TransportMessageBatch(
                        mapRecords(listener, messages),
                        new RocketmqTransportAcknowledgment(messages.size(), ackIndex)
                ));
                return ackIndex.get() >= 0 ? ConsumeOrderlyStatus.SUCCESS : ConsumeOrderlyStatus.SUSPEND_CURRENT_QUEUE_A_MOMENT;
            });
        } else {
            consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
                AtomicInteger ackIndex = new AtomicInteger(-1);
                batchListener.onBatch(listener, new TransportMessageBatch(
                        mapRecords(listener, messages),
                        new RocketmqTransportAcknowledgment(messages.size(), ackIndex)
                ));
                int committedIndex = ackIndex.get();
                if (committedIndex < 0) {
                    return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                }
                context.setAckIndex(committedIndex);
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
        }
        for (RocketmqConsumerHook hook : hooks) {
            hook.customize(consumer, listener.definition());
        }
        validateConsumerInvariants(consumer, listener.definition());
        return consumer;
    }

    private List<TransportMessageRecord> mapRecords(RegisteredListener listener, List<MessageExt> messages) {
        List<TransportMessageRecord> records = new ArrayList<>(messages.size());
        for (MessageExt message : messages) {
            Map<String, String> attributes = new LinkedHashMap<>();
            if (message.getProperties() != null) {
                attributes.putAll(message.getProperties());
            }
            attributes.putIfAbsent("x-rocketmq-message-id", message.getMsgId());
            records.add(new TransportMessageRecord(
                    listener.definition().getTopic(),
                    message.getQueueId(),
                    message.getQueueOffset(),
                    null,
                    new String(message.getBody(), StandardCharsets.UTF_8),
                    attributes
            ));
        }
        return records;
    }

    private void validateConsumerInvariants(DefaultMQPushConsumer consumer,
                                            org.dw.reliablemessage.api.listener.ListenerDefinition definition) {
        int expectedConcurrency = Math.max(1, definition.getConcurrency());
        if (!definition.getGroup().equals(consumer.getConsumerGroup())) {
            throw new IllegalStateException("RocketmqConsumerHook 不允许修改 consumerGroup");
        }
        if (consumer.getConsumeThreadMin() != expectedConcurrency
                || consumer.getConsumeThreadMax() != expectedConcurrency) {
            throw new IllegalStateException("RocketmqConsumerHook 不允许修改 concurrency");
        }
    }

    private static final class RocketmqTransportAcknowledgment implements TransportAcknowledgment {

        private final int size;
        private final AtomicInteger ackIndex;

        private RocketmqTransportAcknowledgment(int size, AtomicInteger ackIndex) {
            this.size = size;
            this.ackIndex = ackIndex;
        }

        @Override
        public void acknowledge() {
            ackIndex.set(size - 1);
        }

        @Override
        public void acknowledge(int index) {
            ackIndex.set(index);
        }
    }
}
