package org.dw.reliablemessage.transport.rabbitmq;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.rabbitmq.client.Channel;

import org.dw.reliablemessage.api.constant.ReliableMessageProviders;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle;
import org.dw.reliablemessage.core.transport.TransportAcknowledgment;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportMessageRecord;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.rabbitmq.api.hook.RabbitmqConsumerContainerHook;
import org.dw.reliablemessage.rabbitmq.api.spec.RabbitmqDestination;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;

/**
 * RabbitMQ 消费绑定器。
 */
public class RabbitmqMessageTransportConsumerBinder implements MessageTransportConsumerBinder {

    private final ConnectionFactory connectionFactory;
    private final List<RabbitmqConsumerContainerHook> hooks;

    public RabbitmqMessageTransportConsumerBinder(ConnectionFactory connectionFactory,
                                                  List<RabbitmqConsumerContainerHook> hooks) {
        this.connectionFactory = connectionFactory;
        this.hooks = hooks;
    }

    @Override
    public String provider() {
        return ReliableMessageProviders.RABBITMQ;
    }

    @Override
    public List<MessageTransportConsumerHandle> bind(ListenerRegistry registry,
                                                     MessageTransportBatchListener batchListener,
                                                     TransportConsumerRebalanceListener rebalanceListener) {
        List<MessageTransportConsumerHandle> handles = new ArrayList<>();
        for (RegisteredListener listener : registry.listeners()) {
            handles.add(new RabbitmqMessageTransportConsumerHandle(createContainer(listener, batchListener)));
        }
        return handles;
    }

    private SimpleMessageListenerContainer createContainer(RegisteredListener registeredListener,
                                                           MessageTransportBatchListener batchListener) {
        RabbitmqDestination destination = RabbitmqDestination.parse(registeredListener.definition().getTopic()).requireConsumerDestination();
        SimpleMessageListenerContainer container = new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(destination.queue());
        container.setConcurrentConsumers(Math.max(1, registeredListener.definition().getConcurrency()));
        container.setMaxConcurrentConsumers(Math.max(1, registeredListener.definition().getConcurrency()));
        container.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        container.setPrefetchCount(1);
        container.setConsumerTagStrategy(queue -> "reliable-message-" + registeredListener.definition().getId());
        container.setMessageListener((ChannelAwareMessageListener) (message, channel) -> batchListener.onBatch(
                registeredListener,
                new TransportMessageBatch(
                        List.of(mapRecord(registeredListener, message)),
                        new RabbitmqTransportAcknowledgment(channel, message.getMessageProperties().getDeliveryTag())
                )
        ));
        container.setBeanName("reliableMessageRabbitContainer-" + registeredListener.definition().getId());
        for (RabbitmqConsumerContainerHook hook : hooks) {
            hook.customize(container, registeredListener.definition());
        }
        validateContainerInvariants(container, destination.queue(), registeredListener.definition().getConcurrency());
        return container;
    }

    private void validateContainerInvariants(SimpleMessageListenerContainer container,
                                             String queue,
                                             int concurrency) {
        int expectedConcurrency = Math.max(1, concurrency);
        if (container.getQueueNames() == null
                || container.getQueueNames().length != 1
                || !queue.equals(container.getQueueNames()[0])) {
            throw new IllegalStateException("RabbitmqConsumerContainerHook 不允许修改 queue");
        }
        Integer concurrentConsumers = readContainerConcurrency(container, "concurrentConsumers");
        Integer maxConcurrentConsumers = readContainerConcurrency(container, "maxConcurrentConsumers");
        if (concurrentConsumers == null
                || concurrentConsumers != expectedConcurrency
                || maxConcurrentConsumers == null
                || maxConcurrentConsumers != expectedConcurrency) {
            throw new IllegalStateException("RabbitmqConsumerContainerHook 不允许修改 concurrency");
        }
        if (container.getAcknowledgeMode() != AcknowledgeMode.MANUAL) {
            throw new IllegalStateException("RabbitmqConsumerContainerHook 不允许修改 ackMode");
        }
        if (!(container.getMessageListener() instanceof ChannelAwareMessageListener)) {
            throw new IllegalStateException("RabbitmqConsumerContainerHook 不允许替换框架消息监听器");
        }
    }

    private Integer readContainerConcurrency(SimpleMessageListenerContainer container,
                                             String fieldName) {
        try {
            Field field = SimpleMessageListenerContainer.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            Object value = field.get(container);
            return value instanceof Integer integer ? integer : null;
        } catch (ReflectiveOperationException exception) {
            return null;
        }
    }

    private TransportMessageRecord mapRecord(RegisteredListener registeredListener, Message message) {
        Map<String, String> attributes = new LinkedHashMap<>();
        if (message.getMessageProperties().getHeaders() != null) {
            message.getMessageProperties().getHeaders().forEach((key, value) -> {
                if (key == null || key.isBlank() || value == null) {
                    return;
                }
                attributes.put(key, String.valueOf(value));
            });
        }
        return new TransportMessageRecord(
                registeredListener.definition().getTopic(),
                0,
                message.getMessageProperties().getDeliveryTag(),
                null,
                new String(message.getBody(), StandardCharsets.UTF_8),
                attributes
        );
    }

    private static final class RabbitmqMessageTransportConsumerHandle implements MessageTransportConsumerHandle {

        private final SimpleMessageListenerContainer container;

        private RabbitmqMessageTransportConsumerHandle(SimpleMessageListenerContainer container) {
            this.container = container;
        }

        @Override
        public void start() {
            container.start();
        }

        @Override
        public void stop() {
            container.stop();
        }

        @Override
        public boolean isRunning() {
            return container.isRunning();
        }
    }

    private static final class RabbitmqTransportAcknowledgment implements TransportAcknowledgment {

        private final Channel channel;
        private final long deliveryTag;

        private RabbitmqTransportAcknowledgment(Channel channel, long deliveryTag) {
            this.channel = channel;
            this.deliveryTag = deliveryTag;
        }

        @Override
        public void acknowledgeAll() {
            doAcknowledge();
        }

        private void doAcknowledge() {
            try {
                channel.basicAck(deliveryTag, false);
            } catch (Exception exception) {
                throw new IllegalStateException("RabbitMQ acknowledge 失败", exception);
            }
        }
    }
}
