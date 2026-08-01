package org.dw.netty.sample.interceptor;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.netty.sample.message.LoginMessage;
import org.junit.jupiter.api.Test;

class RequestValidationInterceptorTest {

    private final RequestValidationInterceptor interceptor = new RequestValidationInterceptor();

    @Test
    void shouldAcceptValidLoginMessage() {
        LoginMessage message = new LoginMessage("dw", "123");

        boolean allowed = interceptor.preProcess(null, message);

        assertThat(allowed).isTrue();
    }

    @Test
    void shouldRejectTooShortPassword() {
        LoginMessage message = new LoginMessage("dw", "12");

        boolean allowed = interceptor.preProcess(null, message);

        assertThat(allowed).isFalse();
    }

}
