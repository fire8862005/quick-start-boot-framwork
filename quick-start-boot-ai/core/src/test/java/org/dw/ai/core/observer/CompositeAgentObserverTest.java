package org.dw.ai.core.observer;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.port.AgentEventListener;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * 验证监听器异常不会反向拖垮主链路。
 */
class CompositeAgentObserverTest {

    @Test
    void shouldIgnoreSingleListenerFailure() {
        AtomicBoolean secondInvoked = new AtomicBoolean(false);
        AgentEventListener broken = event -> {
            throw new IllegalStateException("boom");
        };
        AgentEventListener second = event -> secondInvoked.set(true);
        CompositeAgentObserver observer = new CompositeAgentObserver(List.of(broken, second));

        assertThatCode(() -> observer.observe(new AgentEvent(
                "agent.test",
                "run-1",
                "wf-1",
                "n1",
                LocalDateTime.now(),
                Map.of()))).doesNotThrowAnyException();
        org.assertj.core.api.Assertions.assertThat(secondInvoked.get()).isTrue();
    }

}
