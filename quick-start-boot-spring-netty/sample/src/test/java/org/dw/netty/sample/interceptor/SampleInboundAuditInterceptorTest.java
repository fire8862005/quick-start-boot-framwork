package org.dw.netty.sample.interceptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.inbound.InboundInterceptorFailurePolicy;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.service.SampleInboundAuditService;
import org.junit.jupiter.api.Test;

class SampleInboundAuditInterceptorTest {

    @Test
    void shouldRecordAuditAndReturnOriginalMessage() {
        SampleInboundAuditService auditService = new SampleInboundAuditService();
        SampleInboundAuditInterceptor interceptor = new SampleInboundAuditInterceptor(auditService);
        LoginMessage message = new LoginMessage("dw", "123");

        LoginMessage intercepted = (LoginMessage) interceptor.intercept(mockContext("conn-sample-1"), message);

        assertThat(intercepted).isSameAs(message);
        assertThat(interceptor.failurePolicy()).isEqualTo(InboundInterceptorFailurePolicy.CONTINUE);
        assertThat(auditService.snapshot()).singleElement().satisfies(entry -> {
            assertThat(entry.messageId()).isEqualTo(message.getId());
            assertThat(entry.messageType()).isEqualTo("LoginMessage");
            assertThat(entry.connectionId()).isEqualTo("conn-sample-1");
        });
    }

    private MessageContext mockContext(String connectionId) {
        MessageContext context = mock(MessageContext.class);
        when(context.connectionId()).thenReturn(connectionId);
        return context;
    }

}
