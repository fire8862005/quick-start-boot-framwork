package org.dw.netty.sample.interceptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.service.SampleInboundAuditService;
import org.junit.jupiter.api.Test;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.Attribute;
import org.dw.netty.common.constant.ChannelAttributes;

class SampleInboundAuditInterceptorTest {

    @Test
    void shouldRecordAuditAndReturnOriginalMessage() {
        SampleInboundAuditService auditService = new SampleInboundAuditService();
        SampleInboundAuditInterceptor interceptor = new SampleInboundAuditInterceptor(auditService);
        LoginMessage message = new LoginMessage("dw", "123");

        LoginMessage intercepted = (LoginMessage) interceptor.intercept(mockContext("conn-sample-1"), message);

        assertThat(intercepted).isSameAs(message);
        assertThat(interceptor.failurePolicy()).isEqualTo(InboundInterceptorFailurePolicy.CONTINUE);
        assertThat(auditService.snapshot())
                .singleElement()
                .satisfies(entry -> {
                    assertThat(entry.messageId()).isEqualTo(message.getId());
                    assertThat(entry.messageType()).isEqualTo("LoginMessage");
                    assertThat(entry.connectionId()).isEqualTo("conn-sample-1");
                });
    }

    @SuppressWarnings("unchecked")
    private ChannelHandlerContext mockContext(String connectionId) {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        Attribute<String> connectionAttribute = mock(Attribute.class);
        when(ctx.channel()).thenReturn(channel);
        when(channel.attr(ChannelAttributes.CONNECTION_ID)).thenReturn(connectionAttribute);
        when(connectionAttribute.get()).thenReturn(connectionId);
        return ctx;
    }
}
