package org.dw.reliablemessage.transport.rabbitmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rabbitmq.client.Channel;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.core.listener.ListenerRegistry;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.core.transport.TransportMessageBatch;
import org.dw.reliablemessage.core.transport.TransportConsumerRebalanceListener;
import org.dw.reliablemessage.rabbitmq.api.hook.RabbitmqConsumerContainerHook;
import org.dw.reliablemessage.rabbitmq.api.hook.RabbitmqProducerMessageHook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;

/**
 * RabbitMQ Hook 测试。
 */
class RabbitmqTransportHookTest {

    @Test
    void shouldApplyProducerMessageCustomizer() {
        RabbitTemplate rabbitTemplate = confirmedRabbitTemplate();
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        RabbitmqProducerMessageHook hook = (message, source) -> message.getMessageProperties()
            .setHeader("x-custom", "yes");
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(rabbitTemplate, digestGenerator,
                List.of(hook), ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key-a",
                "payload");
        message.setDigest("digest-a");

        sender.send(message);

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(any(String.class), any(String.class), messageCaptor.capture(),
                any(CorrelationData.class));
        assertThat(messageCaptor.getValue().getMessageProperties().getHeaders()).containsEntry("x-custom", "yes");
    }

    @Test
    void shouldApplyHeadersFromRabbitmqSendContext() {
        RabbitTemplate rabbitTemplate = confirmedRabbitTemplate();
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(rabbitTemplate, digestGenerator,
                List.of(), ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key-a",
                "payload");
        message.setDigest("digest-a");

        RabbitmqSendContextHolder.set(new RabbitmqSendContextHolder.RabbitmqSendContext(Map.of("x-spec", "header")));
        try {
            sender.send(message);
        }
        finally {
            RabbitmqSendContextHolder.clear();
        }

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(any(String.class), any(String.class), messageCaptor.capture(),
                any(CorrelationData.class));
        assertThat(messageCaptor.getValue().getMessageProperties().getHeaders()).containsEntry("x-spec", "header");
    }

    @Test
    void shouldRestoreFrameworkAndTraceHeadersAfterProducerHook() {
        RabbitTemplate rabbitTemplate = confirmedRabbitTemplate();
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        ReliableMessageTraceContextBridge traceContextBridge = new ReliableMessageTraceContextBridge() {
            @Override
            public Map<String, String> captureCurrentContext() {
                return Map.of(ReliableMessageTraceLogKeys.TRACE_PARENT,
                        "00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01",
                        ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=rabbit");
            }
        };
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(rabbitTemplate, digestGenerator,
                List.of((amqpMessage, source) -> {
                    amqpMessage.getMessageProperties()
                        .setHeader(ReliableMessageAttributeKeys.DIGEST.name(), "tampered");
                    amqpMessage.getMessageProperties()
                        .setHeader(ReliableMessageTraceLogKeys.TRACE_PARENT, "tampered-trace");
                }), traceContextBridge);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key-a",
                "payload");
        message.setDigest("digest-a");

        sender.send(message);

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(any(String.class), any(String.class), messageCaptor.capture(),
                any(CorrelationData.class));
        assertThat(messageCaptor.getValue().getMessageProperties().getHeaders())
            .containsEntry(ReliableMessageAttributeKeys.DIGEST.name(), "digest-a")
            .containsEntry(ReliableMessageTraceLogKeys.TRACE_PARENT,
                    "00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01")
            .containsEntry(ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=rabbit");
    }

    @Test
    void shouldRejectProducerHookThatChangesPayload() {
        RabbitTemplate rabbitTemplate = confirmedRabbitTemplate();
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(rabbitTemplate, digestGenerator,
                List.of((amqpMessage, source) -> amqpMessage.getMessageProperties().setHeader("ignored", "x")),
                ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key-a",
                "payload");
        message.setDigest("digest-a");

        Message mutatingMessage = new Message("tampered".getBytes(StandardCharsets.UTF_8),
                new org.springframework.amqp.core.MessageProperties());
        RabbitmqProducerMessageHook badHook = (amqpMessage, source) -> {
            org.springframework.test.util.ReflectionTestUtils.setField(amqpMessage, "body", mutatingMessage.getBody());
        };
        RabbitmqMessageTransportSender badSender = new RabbitmqMessageTransportSender(rabbitTemplate, digestGenerator,
                List.of(badHook), ReliableMessageTraceContextBridge.NO_OP);

        assertThatThrownBy(() -> badSender.send(message)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("payload");
    }

    private RabbitTemplate confirmedRabbitTemplate() {
        RabbitTemplate template = mock(RabbitTemplate.class);
        ConnectionFactory connectionFactory = mock(ConnectionFactory.class);
        when(template.getConnectionFactory()).thenReturn(connectionFactory);
        when(connectionFactory.isPublisherConfirms()).thenReturn(true);
        when(connectionFactory.isPublisherReturns()).thenReturn(true);
        when(template.isMandatoryFor(any(Message.class))).thenReturn(true);
        return template;
    }

    @Test
    void shouldFailFastWithoutPublisherConfirmsAndReturns() {
        RabbitTemplate template = mock(RabbitTemplate.class);
        when(template.getConnectionFactory()).thenReturn(mock(ConnectionFactory.class));

        assertThatThrownBy(() -> new RabbitmqMessageTransportSender(template,
                mock(ReliableMessageDigestGenerator.class), List.of(), ReliableMessageTraceContextBridge.NO_OP))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("publisher confirms");
    }

    @Test
    void shouldFailSendWhenMandatoryPublishingIsDisabled() {
        RabbitTemplate template = confirmedRabbitTemplate();
        when(template.isMandatoryFor(any(Message.class))).thenReturn(false);
        ReliableMessageDigestGenerator generator = mock(ReliableMessageDigestGenerator.class);
        when(generator.serialize(any(ReliableMessage.class))).thenReturn("{}");
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(template, generator, List.of(),
                ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key",
                "payload");

        assertThatThrownBy(() -> sender.send(message).join()).hasCauseInstanceOf(IllegalStateException.class)
            .hasMessageContaining("mandatory");
    }

    @Test
    void shouldWaitForRabbitBrokerPublisherConfirm() {
        RabbitTemplate template = confirmedRabbitTemplate();
        ArgumentCaptor<CorrelationData> correlation = ArgumentCaptor.forClass(CorrelationData.class);
        ReliableMessageDigestGenerator generator = mock(ReliableMessageDigestGenerator.class);
        when(generator.serialize(any(ReliableMessage.class))).thenReturn("{}");
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(template, generator, List.of(),
                ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key",
                "payload");

        CompletableFuture<org.dw.reliablemessage.core.transport.TransportSendResult> result = sender.send(message);
        verify(template).send(any(String.class), any(String.class), any(Message.class), correlation.capture());
        assertThat(result).isNotCompleted();
        correlation.getValue().getFuture().complete(new CorrelationData.Confirm(true, "ack"));
        assertThat(result.join().topic()).isEqualTo(message.getTopic());
    }

    @Test
    void shouldFailWhenRabbitBrokerRejectsPublisherConfirm() {
        RabbitTemplate template = confirmedRabbitTemplate();
        ArgumentCaptor<CorrelationData> correlation = ArgumentCaptor.forClass(CorrelationData.class);
        ReliableMessageDigestGenerator generator = mock(ReliableMessageDigestGenerator.class);
        when(generator.serialize(any(ReliableMessage.class))).thenReturn("{}");
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(template, generator, List.of(),
                ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key",
                "payload");

        CompletableFuture<org.dw.reliablemessage.core.transport.TransportSendResult> result = sender.send(message);
        verify(template).send(any(String.class), any(String.class), any(Message.class), correlation.capture());
        correlation.getValue().getFuture().complete(new CorrelationData.Confirm(false, "nack"));

        assertThatThrownBy(result::join).hasCauseInstanceOf(IllegalStateException.class).hasMessageContaining("nack");
    }

    @Test
    void shouldFailWhenRabbitBrokerReturnsUnroutableMessage() {
        RabbitTemplate template = confirmedRabbitTemplate();
        ArgumentCaptor<CorrelationData> correlation = ArgumentCaptor.forClass(CorrelationData.class);
        ReliableMessageDigestGenerator generator = mock(ReliableMessageDigestGenerator.class);
        when(generator.serialize(any(ReliableMessage.class))).thenReturn("{}");
        RabbitmqMessageTransportSender sender = new RabbitmqMessageTransportSender(template, generator, List.of(),
                ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rabbitmq://destination?exchange=demo.exchange&routingKey=order.paid", "TYPE", "DEFAULT", "key",
                "payload");

        CompletableFuture<org.dw.reliablemessage.core.transport.TransportSendResult> result = sender.send(message);
        verify(template).send(any(String.class), any(String.class), any(Message.class), correlation.capture());
        correlation.getValue()
            .setReturned(new org.springframework.amqp.core.ReturnedMessage(
                    new Message(new byte[0], new MessageProperties()), 312, "NO_ROUTE", "exchange", "routing-key"));
        correlation.getValue().getFuture().complete(new CorrelationData.Confirm(true, "ack"));

        assertThatThrownBy(result::join).hasCauseInstanceOf(IllegalStateException.class).hasMessageContaining("未路由");
    }

    @Test
    void shouldApplyConsumerContainerCustomizer() {
        ConnectionFactory connectionFactory = mock(ConnectionFactory.class);
        RabbitmqConsumerContainerHook hook = (container, definition) -> container
            .setBeanName("custom-" + definition.getId());
        RabbitmqMessageTransportConsumerBinder binder = new RabbitmqMessageTransportConsumerBinder(connectionFactory,
                List.of(hook));
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
            .id("listener-a")
            .topic("rabbitmq://destination?queue=order.queue")
            .group("order.queue")
            .concurrency(1)
            .timeout(Duration.ofSeconds(5))
            .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, msg -> {
        })));

        List<org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle> handles = binder.bind(registry,
                mock(MessageTransportBatchListener.class), mock(TransportConsumerRebalanceListener.class));

        assertThat(handles).hasSize(1);
        Object container = org.springframework.test.util.ReflectionTestUtils.getField(handles.get(0), "container");
        assertThat(container).isInstanceOf(SimpleMessageListenerContainer.class);
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(container, "beanName"))
            .isEqualTo("custom-listener-a");
    }

    @Test
    void shouldAcknowledgeRabbitmqMessagesWithoutBrokerDeadLetterNackByDefault() throws Exception {
        ConnectionFactory connectionFactory = mock(ConnectionFactory.class);
        RabbitmqMessageTransportConsumerBinder binder = new RabbitmqMessageTransportConsumerBinder(connectionFactory,
                List.of());
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
            .id("listener-a")
            .topic("rabbitmq://destination?queue=order.queue")
            .group("order.queue")
            .concurrency(1)
            .timeout(Duration.ofSeconds(5))
            .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, msg -> {
        })));
        MessageTransportBatchListener batchListener = mock(MessageTransportBatchListener.class);
        List<org.dw.reliablemessage.core.transport.MessageTransportConsumerHandle> handles = binder.bind(registry,
                batchListener, mock(TransportConsumerRebalanceListener.class));
        SimpleMessageListenerContainer container = (SimpleMessageListenerContainer) org.springframework.test.util.ReflectionTestUtils
            .getField(handles.get(0), "container");
        ChannelAwareMessageListener listener = (ChannelAwareMessageListener) container.getMessageListener();
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(7L);
        Message message = new Message("{\"demo\":true}".getBytes(StandardCharsets.UTF_8), properties);
        Channel channel = mock(Channel.class);

        listener.onMessage(message, channel);

        ArgumentCaptor<TransportMessageBatch> batchCaptor = ArgumentCaptor.forClass(TransportMessageBatch.class);
        verify(batchListener).onBatch(any(RegisteredListener.class), batchCaptor.capture());
        batchCaptor.getValue().acknowledgment().acknowledgeAll();
        verify(channel).basicAck(7L, false);
        verify(channel, never()).basicNack(any(Long.class), any(Boolean.class), any(Boolean.class));
        verify(channel, never()).basicReject(any(Long.class), any(Boolean.class));
    }

    @Test
    void shouldRejectConsumerHookThatChangesConcurrency() {
        ConnectionFactory connectionFactory = mock(ConnectionFactory.class);
        RabbitmqConsumerContainerHook hook = (container, definition) -> {
            container.setMaxConcurrentConsumers(2);
            container.setConcurrentConsumers(2);
        };
        RabbitmqMessageTransportConsumerBinder binder = new RabbitmqMessageTransportConsumerBinder(connectionFactory,
                List.of(hook));
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
            .id("listener-a")
            .topic("rabbitmq://destination?queue=order.queue")
            .group("order.queue")
            .concurrency(1)
            .timeout(Duration.ofSeconds(5))
            .build();
        ListenerRegistry registry = new ListenerRegistry(List.of(new RegisteredListener(definition, msg -> {
        })));

        assertThatThrownBy(() -> binder.bind(registry, mock(MessageTransportBatchListener.class),
                mock(TransportConsumerRebalanceListener.class)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("concurrency");
    }

}
