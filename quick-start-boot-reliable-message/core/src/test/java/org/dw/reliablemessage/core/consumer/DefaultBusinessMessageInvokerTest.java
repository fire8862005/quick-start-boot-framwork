package org.dw.reliablemessage.core.consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.dw.reliablemessage.api.exception.ReliableMessageHandleException;
import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.core.listener.ListenerInvoker;
import org.dw.reliablemessage.core.listener.RegisteredListener;
import org.junit.jupiter.api.Test;

class DefaultBusinessMessageInvokerTest {

    private final DefaultBusinessMessageInvoker businessMessageInvoker = new DefaultBusinessMessageInvoker();

    @Test
    void shouldInvokeRegisteredListener() throws Exception {
        ListenerInvoker invoker = mock(ListenerInvoker.class);
        ReliableMessage<String> message = message();

        businessMessageInvoker.invoke(registeredListener(invoker), message);

        verify(invoker).invoke(message);
    }

    @Test
    void shouldWrapBusinessException() {
        ListenerInvoker invoker = ignored -> {
            throw new IllegalStateException("boom");
        };

        assertThatThrownBy(() -> businessMessageInvoker.invoke(registeredListener(invoker), message()))
            .isInstanceOf(ReliableMessageHandleException.class)
            .hasMessage("处理消费消息失败")
            .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldReportMissingListenerWithoutSecondaryNullPointer() {
        assertThatThrownBy(() -> businessMessageInvoker.invoke(null, message()))
            .isInstanceOf(ReliableMessageHandleException.class)
            .hasMessage("未找到消费 listener")
            .hasCauseInstanceOf(IllegalStateException.class);
    }

    private RegisteredListener registeredListener(ListenerInvoker invoker) {
        ListenerDefinition definition = ListenerDefinition.forHandler("handler-invoker", String.class)
            .id("listener-invoker")
            .topic("topic-invoker")
            .group("group-invoker")
            .timeout(Duration.ofSeconds(3))
            .build();
        return new RegisteredListener(definition, invoker);
    }

    private ReliableMessage<String> message() {
        ReliableMessage<String> message = new ReliableMessage<>();
        message.setTopic("topic-invoker");
        message.setDigest("digest-invoker");
        return message;
    }

}
