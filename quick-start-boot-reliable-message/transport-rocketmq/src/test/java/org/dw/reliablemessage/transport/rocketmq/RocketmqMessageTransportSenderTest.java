package org.dw.reliablemessage.transport.rocketmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageQueue;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.dw.reliablemessage.api.constant.ReliableMessageAttributeKeys;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;
import org.dw.reliablemessage.api.observability.ReliableMessageTraceLogKeys;
import org.dw.reliablemessage.core.support.ReliableMessageDigestGenerator;
import org.dw.reliablemessage.core.transport.TransportSendResult;
import org.dw.reliablemessage.rocketmq.api.hook.RocketmqProducerMessageHook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * RocketMQ sender 测试。
 */
class RocketmqMessageTransportSenderTest {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = SendStatus.class, names = "SEND_OK",
            mode = org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE)
    void shouldRejectBrokerResultWithoutSuccessfulDurability(SendStatus status) throws Exception {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        DefaultMQProducer producer = mock(DefaultMQProducer.class);
        when(template.getProducer()).thenReturn(producer);
        ReliableMessageDigestGenerator generator = mock(ReliableMessageDigestGenerator.class);
        when(generator.serialize(any())).thenReturn("{}");
        doAnswer(invocation -> {
            invocation.<SendCallback>getArgument(1)
                .onSuccess(
                        new SendResult(status, "msg-1", "offset-1", new MessageQueue("demo-topic", "broker-a", 0), 1L));
            return null;
        }).when(producer).send(any(Message.class), any(SendCallback.class));
        RocketmqMessageTransportSender sender = new RocketmqMessageTransportSender(template, generator, List.of(),
                ReliableMessageTraceContextBridge.NO_OP);

        CompletableFuture<TransportSendResult> result = sender
            .send(ReliableMessage.of("rocketmq://destination?topic=demo-topic", "TYPE", "DEFAULT", "key", "body"));

        org.assertj.core.api.Assertions.assertThatThrownBy(result::join)
            .hasCauseInstanceOf(IllegalStateException.class)
            .hasMessageContaining(status.name());
    }

    @Test
    void shouldSendViaDefaultProducerAndMapSendResult() throws Exception {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        DefaultMQProducer producer = mock(DefaultMQProducer.class);
        when(template.getProducer()).thenReturn(producer);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        doAnswer(invocation -> {
            SendCallback callback = invocation.getArgument(1);
            callback.onSuccess(new SendResult(SendStatus.SEND_OK, "msg-1", "offset-msg-1",
                    new MessageQueue("demo-topic", "broker-a", 2), 9L));
            return null;
        }).when(producer).send(any(Message.class), any(SendCallback.class));
        RocketmqMessageTransportSender sender = new RocketmqMessageTransportSender(template, digestGenerator, List.of(),
                ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of("rocketmq://destination?topic=demo-topic&tag=order-paid",
                "TYPE", "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        CompletableFuture<TransportSendResult> future = sender.send(message);

        TransportSendResult sendResult = future.join();
        assertThat(sendResult.partition()).isEqualTo(2);
        assertThat(sendResult.offset()).isEqualTo(9L);
        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(producer).send(messageCaptor.capture(), any(SendCallback.class));
        assertThat(messageCaptor.getValue().getBody()).isEqualTo("{\"demo\":true}".getBytes(StandardCharsets.UTF_8));
        assertThat(messageCaptor.getValue().getUserProperty(ReliableMessageAttributeKeys.DIGEST.name()))
            .isEqualTo("digest-a");
    }

    @Test
    void shouldRouteOrderlyMessagesWithMessageGroup() throws Exception {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        DefaultMQProducer producer = mock(DefaultMQProducer.class);
        when(template.getProducer()).thenReturn(producer);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        doAnswer(invocation -> {
            SendCallback callback = invocation.getArgument(3);
            callback.onSuccess(new SendResult(SendStatus.SEND_OK, "msg-1", "offset-msg-1",
                    new MessageQueue("demo-topic", "broker-a", 0), 3L));
            return null;
        }).when(producer).send(any(Message.class), any(), eq("group-a"), any(SendCallback.class));
        RocketmqMessageTransportSender sender = new RocketmqMessageTransportSender(template, digestGenerator, List.of(),
                ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of(
                "rocketmq://destination?topic=demo-topic&tag=order-paid&messageGroup=group-a", "TYPE", "DEFAULT",
                "key-a", "payload");
        message.setDigest("digest-a");

        sender.send(message).join();

        verify(producer).send(any(Message.class), any(), eq("group-a"), any(SendCallback.class));
    }

    @Test
    void shouldApplyProducerMessageCustomizer() throws Exception {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        DefaultMQProducer producer = mock(DefaultMQProducer.class);
        when(template.getProducer()).thenReturn(producer);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        doAnswer(invocation -> {
            SendCallback callback = invocation.getArgument(1);
            callback.onSuccess(new SendResult(SendStatus.SEND_OK, "msg-1", "offset-msg-1",
                    new MessageQueue("demo-topic", "broker-a", 1), 1L));
            return null;
        }).when(producer).send(any(Message.class), any(SendCallback.class));
        RocketmqProducerMessageHook hook = (mqMessage, source) -> mqMessage.putUserProperty("x-custom", "yes");
        RocketmqMessageTransportSender sender = new RocketmqMessageTransportSender(template, digestGenerator,
                List.of(hook), ReliableMessageTraceContextBridge.NO_OP);
        ReliableMessage<String> message = ReliableMessage.of("rocketmq://destination?topic=demo-topic", "TYPE",
                "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        sender.send(message).join();

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(producer).send(messageCaptor.capture(), any(SendCallback.class));
        assertThat(messageCaptor.getValue().getUserProperty("x-custom")).isEqualTo("yes");
    }

    @Test
    void shouldRestoreFrameworkAndTracePropertiesAfterProducerHook() throws Exception {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        DefaultMQProducer producer = mock(DefaultMQProducer.class);
        when(template.getProducer()).thenReturn(producer);
        ReliableMessageDigestGenerator digestGenerator = mock(ReliableMessageDigestGenerator.class);
        when(digestGenerator.serialize(any(ReliableMessage.class))).thenReturn("{\"demo\":true}");
        doAnswer(invocation -> {
            SendCallback callback = invocation.getArgument(1);
            callback.onSuccess(new SendResult(SendStatus.SEND_OK, "msg-1", "offset-msg-1",
                    new MessageQueue("demo-topic", "broker-a", 1), 1L));
            return null;
        }).when(producer).send(any(Message.class), any(SendCallback.class));
        ReliableMessageTraceContextBridge traceContextBridge = new ReliableMessageTraceContextBridge() {
            @Override
            public java.util.Map<String, String> captureCurrentContext() {
                return java.util.Map.of(ReliableMessageTraceLogKeys.TRACE_PARENT,
                        "00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01",
                        ReliableMessageTraceLogKeys.TRACE_STATE, "vendor=rocket");
            }
        };
        RocketmqMessageTransportSender sender = new RocketmqMessageTransportSender(template, digestGenerator,
                List.of((mqMessage, source) -> {
                    mqMessage.putUserProperty(ReliableMessageAttributeKeys.DIGEST.name(), "tampered");
                    mqMessage.putUserProperty(ReliableMessageTraceLogKeys.TRACE_PARENT, "tampered-trace");
                }), traceContextBridge);
        ReliableMessage<String> message = ReliableMessage.of("rocketmq://destination?topic=demo-topic", "TYPE",
                "DEFAULT", "key-a", "payload");
        message.setDigest("digest-a");

        sender.send(message).join();

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(producer).send(messageCaptor.capture(), any(SendCallback.class));
        assertThat(messageCaptor.getValue().getUserProperty(ReliableMessageAttributeKeys.DIGEST.name()))
            .isEqualTo("digest-a");
        assertThat(messageCaptor.getValue().getUserProperty(ReliableMessageTraceLogKeys.TRACE_PARENT))
            .isEqualTo("00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01");
        assertThat(messageCaptor.getValue().getUserProperty(ReliableMessageTraceLogKeys.TRACE_STATE))
            .isEqualTo("vendor=rocket");
    }

}
