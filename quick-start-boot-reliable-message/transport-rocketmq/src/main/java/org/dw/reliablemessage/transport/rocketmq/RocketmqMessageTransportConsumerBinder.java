package org.dw.reliablemessage.transport.rocketmq;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.rocketmq.acl.common.AclClientRPCHook;
import org.apache.rocketmq.acl.common.SessionCredentials;
import org.apache.rocketmq.client.AccessChannel;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.consumer.listener.MessageListenerOrderly;
import org.apache.rocketmq.client.consumer.rebalance.AllocateMessageQueueAveragely;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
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
import org.springframework.util.StringUtils;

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
    public String provider() {
        return ReliableMessageProviders.ROCKETMQ;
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
        public boolean supportsPauseResume() {
            return true;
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
        RocketMQProperties.PushConsumer consumerProperties = resolveConsumerProperties();
        DefaultMQPushConsumer consumer = buildConsumer(listener.definition().getGroup(), consumerProperties);
        applyFrameworkConsumerProperties(consumer, consumerProperties);
        consumer.setConsumeThreadMin(Math.max(1, listener.definition().getConcurrency()));
        consumer.setConsumeThreadMax(Math.max(1, listener.definition().getConcurrency()));
        consumer.setSubscription(new LinkedHashMap<>(Map.of(destination.topic(), destination.selectorExpression())));
        org.apache.rocketmq.client.consumer.listener.MessageListener frameworkMessageListener;
        if (!destination.messageGroup().isBlank()) {
            // 有 messageGroup 时收敛为 orderly + 单条批次，避免 FIFO 语义在消费侧失效。
            consumer.setConsumeMessageBatchMaxSize(1);
            MessageListenerOrderly orderlyListener = (messages, context) -> {
                AtomicInteger ackIndex = new AtomicInteger(-1);
                batchListener.onBatch(listener, new TransportMessageBatch(
                        mapRecords(listener, messages),
                        new RocketmqTransportAcknowledgment(messages.size(), ackIndex)
                ));
                return ackIndex.get() >= 0 ? ConsumeOrderlyStatus.SUCCESS : ConsumeOrderlyStatus.SUSPEND_CURRENT_QUEUE_A_MOMENT;
            };
            frameworkMessageListener = orderlyListener;
            consumer.registerMessageListener(orderlyListener);
        } else {
            MessageListenerConcurrently concurrentListener = (messages, context) -> {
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
            };
            frameworkMessageListener = concurrentListener;
            consumer.registerMessageListener(concurrentListener);
        }
        for (RocketmqConsumerHook hook : hooks) {
            hook.customize(consumer, listener.definition());
        }
        applyFrameworkConsumerProperties(consumer, consumerProperties);
        consumer.setSubscription(new LinkedHashMap<>(Map.of(destination.topic(), destination.selectorExpression())));
        consumer.setMessageListener(frameworkMessageListener);
        if (!destination.messageGroup().isBlank()) {
            consumer.setConsumeMessageBatchMaxSize(1);
        }
        refreshSubscriptionSnapshot(consumer);
        validateConsumerInvariants(consumer, listener.definition(), destination);
        return consumer;
    }

    private RocketMQProperties.PushConsumer resolveConsumerProperties() {
        return rocketMQProperties.getConsumer() == null
                ? new RocketMQProperties.PushConsumer()
                : rocketMQProperties.getConsumer();
    }

    private DefaultMQPushConsumer buildConsumer(String consumerGroup,
                                                RocketMQProperties.PushConsumer consumerProperties) {
        boolean hasAkSk = StringUtils.hasText(consumerProperties.getAccessKey())
                && StringUtils.hasText(consumerProperties.getSecretKey());
        if (hasAkSk) {
            DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(
                    consumerGroup,
                    new AclClientRPCHook(new SessionCredentials(
                            consumerProperties.getAccessKey(),
                            consumerProperties.getSecretKey()
                    )),
                    new AllocateMessageQueueAveragely(),
                    consumerProperties.isEnableMsgTrace(),
                    consumerProperties.getCustomizedTraceTopic()
            );
            consumer.setVipChannelEnabled(false);
            return consumer;
        }
        return new DefaultMQPushConsumer(
                consumerGroup,
                consumerProperties.isEnableMsgTrace(),
                consumerProperties.getCustomizedTraceTopic()
        );
    }

    private void applyFrameworkConsumerProperties(DefaultMQPushConsumer consumer,
                                                  RocketMQProperties.PushConsumer consumerProperties) {
        consumer.setNamesrvAddr(rocketMQProperties.getNameServer());
        if (StringUtils.hasText(rocketMQProperties.getAccessChannel())) {
            consumer.setAccessChannel(AccessChannel.valueOf(rocketMQProperties.getAccessChannel().trim()));
        }
        consumer.setUseTLS(consumerProperties.isTlsEnable());
        if (StringUtils.hasText(consumerProperties.getNamespace())) {
            consumer.setNamespace(consumerProperties.getNamespace());
        }
        if (StringUtils.hasText(consumerProperties.getNamespaceV2())) {
            consumer.setNamespaceV2(consumerProperties.getNamespaceV2());
        }
        if (StringUtils.hasText(consumerProperties.getInstanceName())) {
            consumer.setInstanceName(consumerProperties.getInstanceName());
        }
        // reliable-message 的消费幂等与阻断状态都依赖框架入口能看到历史消息。
        // RocketMQ 原生默认从 last offset 启动，新消费组在路由就绪前已有消息时可能跳过历史消息，
        // 因此这里固定使用 first offset 作为可靠消费基线。
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
    }

    private List<TransportMessageRecord> mapRecords(RegisteredListener listener, List<MessageExt> messages) {
        List<TransportMessageRecord> records = new ArrayList<>(messages.size());
        for (MessageExt message : messages) {
            Map<String, String> attributes = new LinkedHashMap<>();
            if (message.getProperties() != null) {
                attributes.putAll(message.getProperties());
            }
            attributes.putIfAbsent(ReliableMessageAttributeKeys.ROCKETMQ_MESSAGE_ID.name(), message.getMsgId());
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
                                            org.dw.reliablemessage.api.listener.ListenerDefinition definition,
                                            RocketmqDestination destination) {
        int expectedConcurrency = Math.max(1, definition.getConcurrency());
        org.apache.rocketmq.client.consumer.listener.MessageListener frameworkListener =
                consumer.getDefaultMQPushConsumerImpl().getMessageListenerInner();
        if (!definition.getGroup().equals(consumer.getConsumerGroup())) {
            throw new IllegalStateException("RocketmqConsumerHook 不允许修改 consumerGroup");
        }
        if (consumer.getConsumeThreadMin() != expectedConcurrency
                || consumer.getConsumeThreadMax() != expectedConcurrency) {
            throw new IllegalStateException("RocketmqConsumerHook 不允许修改 concurrency");
        }
        if (!(frameworkListener instanceof MessageListenerConcurrently)
                && !(frameworkListener instanceof MessageListenerOrderly)) {
            throw new IllegalStateException("RocketmqConsumerHook 不允许替换框架消息监听器");
        }
        if (destination.messageGroup().isBlank()) {
            if (!(frameworkListener instanceof MessageListenerConcurrently)) {
                throw new IllegalStateException("RocketmqConsumerHook 不允许替换框架消息监听器");
            }
            return;
        }
        if (!(frameworkListener instanceof MessageListenerOrderly)) {
            throw new IllegalStateException("RocketmqConsumerHook 不允许替换框架消息监听器");
        }
        if (consumer.getConsumeMessageBatchMaxSize() != 1) {
            throw new IllegalStateException("RocketmqConsumerHook 不允许修改 orderly batchSize");
        }
    }

    private void refreshSubscriptionSnapshot(DefaultMQPushConsumer consumer) {
        try {
            java.lang.reflect.Method copySubscription = consumer.getDefaultMQPushConsumerImpl()
                    .getClass()
                    .getDeclaredMethod("copySubscription");
            copySubscription.setAccessible(true);
            copySubscription.invoke(consumer.getDefaultMQPushConsumerImpl());
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("RocketMQ subscription 校验准备失败", exception);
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
        public void acknowledgeAll() {
            ackIndex.set(size - 1);
        }

        @Override
        public boolean supportsPrefixAcknowledge() {
            return true;
        }

        @Override
        public void acknowledgePrefix(int index) {
            ackIndex.set(index);
        }
    }
}
