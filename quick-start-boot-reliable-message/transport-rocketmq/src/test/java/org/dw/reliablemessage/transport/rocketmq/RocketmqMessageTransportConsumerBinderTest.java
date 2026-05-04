package org.dw.reliablemessage.transport.rocketmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.List;

import org.apache.rocketmq.acl.common.AclClientRPCHook;
import org.apache.rocketmq.client.AccessChannel;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.consumer.listener.MessageListenerOrderly;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.spring.autoconfigure.RocketMQProperties;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.dw.reliablemessage.core.transport.MessageTransportBatchListener;
import org.dw.reliablemessage.rocketmq.api.hook.RocketmqConsumerHook;
import org.junit.jupiter.api.Test;

/**
 * RocketMQ consumer binder 测试。
 */
class RocketmqMessageTransportConsumerBinderTest {

    @Test
    void shouldApplyOfficialRocketmqConsumerClientProperties() {
        RocketMQProperties properties = new RocketMQProperties();
        properties.setNameServer("127.0.0.1:9876");
        properties.setAccessChannel("CLOUD");
        RocketMQProperties.PushConsumer consumerProperties = new RocketMQProperties.PushConsumer();
        consumerProperties.setAccessKey("ak-demo");
        consumerProperties.setSecretKey("sk-demo");
        consumerProperties.setEnableMsgTrace(true);
        consumerProperties.setCustomizedTraceTopic("TRACE_DEMO");
        consumerProperties.setTlsEnable(true);
        consumerProperties.setNamespace("ns-demo");
        consumerProperties.setNamespaceV2("nsv2-demo");
        consumerProperties.setInstanceName("instance-demo");
        properties.setConsumer(consumerProperties);
        RocketmqMessageTransportConsumerBinder binder = new RocketmqMessageTransportConsumerBinder(properties, List.of());

        DefaultMQPushConsumer consumer = createConsumer(binder,
                buildRegisteredListener("rocketmq://destination?topic=demo-topic&tag=order-paid", 2));

        assertThat(consumer.getNamesrvAddr()).isEqualTo("127.0.0.1:9876");
        assertThat(consumer.getAccessChannel()).isEqualTo(AccessChannel.CLOUD);
        assertThat(consumer.isUseTLS()).isTrue();
        assertThat(consumer.getNamespace()).isEqualTo("ns-demo");
        assertThat(consumer.getNamespaceV2()).isEqualTo("nsv2-demo");
        assertThat(consumer.getInstanceName()).isEqualTo("instance-demo");
        assertThat(consumer.isVipChannelEnabled()).isFalse();
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(consumer, "rpcHook"))
                .isInstanceOf(AclClientRPCHook.class);
    }

    @Test
    void shouldConsumeFromFirstOffsetByDefaultForReliableDelivery() {
        RocketmqMessageTransportConsumerBinder binder = new RocketmqMessageTransportConsumerBinder(new RocketMQProperties(), List.of());

        DefaultMQPushConsumer consumer = createConsumer(binder,
                buildRegisteredListener("rocketmq://destination?topic=demo-topic&tag=order-paid", 1));

        assertThat(consumer.getConsumeFromWhere()).isEqualTo(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
    }

    @Test
    void shouldRestoreFrameworkSubscriptionAfterConsumerHook() {
        RocketmqConsumerHook hook = (consumer, definition) -> consumer.setSubscription(java.util.Map.of("changed-topic", "*"));
        RocketmqMessageTransportConsumerBinder binder = new RocketmqMessageTransportConsumerBinder(new RocketMQProperties(), List.of(hook));

        DefaultMQPushConsumer consumer = createConsumer(binder,
                buildRegisteredListener("rocketmq://destination?topic=demo-topic&tag=order-paid", 1));

        java.util.concurrent.ConcurrentMap<String, org.apache.rocketmq.remoting.protocol.heartbeat.SubscriptionData> subscriptions =
                consumer.getDefaultMQPushConsumerImpl().getSubscriptionInner();
        assertThat(subscriptions)
                .containsKey("demo-topic")
                .doesNotContainKey("changed-topic");
        assertThat(subscriptions.get("demo-topic").getSubString()).isEqualTo("order-paid");
    }

    @Test
    void shouldRejectConsumerHookThatReplacesFrameworkMessageListener() {
        RocketmqConsumerHook hook = (consumer, definition) ->
                consumer.registerMessageListener((MessageListenerOrderly) (messages, context) -> org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyStatus.SUCCESS);
        RocketmqMessageTransportConsumerBinder binder = new RocketmqMessageTransportConsumerBinder(new RocketMQProperties(), List.of(hook));

        assertThatThrownBy(() -> createConsumer(binder,
                buildRegisteredListener("rocketmq://destination?topic=demo-topic", 1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("消息监听器");
    }

    @Test
    void shouldRestoreFrameworkOrderlyBatchSizeAfterConsumerHook() {
        RocketmqConsumerHook hook = (consumer, definition) -> consumer.setConsumeMessageBatchMaxSize(4);
        RocketmqMessageTransportConsumerBinder binder = new RocketmqMessageTransportConsumerBinder(new RocketMQProperties(), List.of(hook));

        DefaultMQPushConsumer consumer = createConsumer(binder,
                buildRegisteredListener("rocketmq://destination?topic=demo-topic&messageGroup=group-a", 1));

        assertThat(consumer.getConsumeMessageBatchMaxSize()).isEqualTo(1);
    }

    private DefaultMQPushConsumer createConsumer(RocketmqMessageTransportConsumerBinder binder,
                                                 RegisteredListener listener) {
        return org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                binder,
                "createConsumer",
                listener,
                mock(MessageTransportBatchListener.class)
        );
    }

    private RegisteredListener buildRegisteredListener(String topic, int concurrency) {
        ListenerDefinition definition = ListenerDefinition.forHandler("handler", String.class)
                .id("listener-a")
                .topic(topic)
                .group("consumer-group-a")
                .concurrency(concurrency)
                .timeout(Duration.ofSeconds(5))
                .build();
        return new RegisteredListener(definition, message -> {
        });
    }
}
