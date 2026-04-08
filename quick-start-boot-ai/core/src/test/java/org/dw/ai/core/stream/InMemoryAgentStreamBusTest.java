package org.dw.ai.core.stream;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryAgentStreamBusTest {

    @Test
    void shouldOnlyDispatchMatchedEvents() throws Exception {
        InMemoryAgentStreamBus bus = new InMemoryAgentStreamBus();
        List<AgentStreamEvent> received = new ArrayList<>();
        AgentStreamSubscriptionRegistry registry = bus;

        AutoCloseable closeable = registry.registerListener(event -> "run-1".equals(event.runId()), received::add);
        bus.publish(new AgentStreamEvent("evt-1", "run-1", "wf-1", "agent-main", null, "agent-main", "node", "stream-1", null, 1,
                AgentStreamEventType.RUN_STARTED, AgentStreamPayloadType.STATUS, "started", LocalDateTime.now()));
        bus.publish(new AgentStreamEvent("evt-2", "run-2", "wf-2", "agent-main", null, "agent-main", "node", "stream-2", null, 1,
                AgentStreamEventType.RUN_STARTED, AgentStreamPayloadType.STATUS, "started", LocalDateTime.now()));
        closeable.close();

        bus.publish(new AgentStreamEvent("evt-3", "run-1", "wf-3", "agent-main", null, "agent-main", "node", "stream-3", null, 1,
                AgentStreamEventType.RUN_STARTED, AgentStreamPayloadType.STATUS, "started", LocalDateTime.now()));

        assertThat(received).hasSize(1);
        assertThat(received.get(0).runId()).isEqualTo("run-1");
    }

    @Test
    void shouldContinueDispatchingWhenListenerThrows() {
        InMemoryAgentStreamBus bus = new InMemoryAgentStreamBus();
        List<AgentStreamEvent> safe = new ArrayList<>();
        AgentStreamEvent event = new AgentStreamEvent("evt-throw", "run-throw", "wf", "agent-main", null, "agent-main", "node", "stream", null,
                1, AgentStreamEventType.RUN_STARTED, AgentStreamPayloadType.STATUS, "trigger", LocalDateTime.now());
        bus.registerListener(e -> true, e -> {
            throw new IllegalStateException("boom");
        });
        bus.registerListener(e -> true, safe::add);

        bus.publish(event);

        assertThat(safe).hasSize(1);
    }
}
