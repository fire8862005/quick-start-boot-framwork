package org.dw.ai.orchestration.liteflow.cmp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.annotation.AgentMemoryPolicy;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.api.model.AgentMemoryCandidate;
import org.dw.ai.api.model.AgentMemoryQuery;
import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;
import org.dw.ai.api.port.AgentMemoryStore;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.core.memory.AgentMemoryPolicyRegistry;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class AgentMemoryComponentsTest {

    @Test
    void shouldRespectTopKAfterPreferenceFallback() {
        AgentMemoryReadComponent component = new AgentMemoryReadComponent();
        ReflectionTestUtils.setField(component, "agentMemoryStore", new PreferenceFallbackMemoryStore());
        ReflectionTestUtils.setField(component, "agentExecutionOptions", new AgentExecutionOptions(4, 2));
        ReflectionTestUtils.setField(component, "agentObserver", (AgentObserver) event -> {
        });

        AgentState state = new AgentState();
        state.setOwnerId("u1");
        state.setSessionId("s1");
        state.setInputText("以后回答简洁一点");
        AgentFlowContext context = new AgentFlowContext();
        context.setState(state);

        component.doProcess(context);

        assertThat(state.getRetrievedMemories()).hasSize(2);
        assertThat(state.getRetrievedMemories())
                .extracting(AgentMemoryRecord::memoryType)
                .contains("preference");
    }

    @Test
    void shouldSelectNamedMemoryPolicyWhenStateProvidesPolicyName() {
        CapturingMemoryStore memoryStore = new CapturingMemoryStore();
        AgentMemoryWriteComponent component = new AgentMemoryWriteComponent();
        ReflectionTestUtils.setField(component, "agentMemoryPolicyRegistry",
                new AgentMemoryPolicyRegistry(List.of(new DefaultPolicy(), new SecondaryPolicy())));
        ReflectionTestUtils.setField(component, "agentMemoryStore", memoryStore);
        ReflectionTestUtils.setField(component, "modelGateway", new NoopModelGateway());

        AgentState state = new AgentState();
        state.setOwnerId("u2");
        state.setSessionId("s2");
        state.setInputText("记录这个偏好");
        state.putAttribute(AgentStateAttributeKeys.MEMORY_POLICY_NAME, "secondary");
        AgentFlowContext context = new AgentFlowContext();
        context.setState(state);

        component.doProcess(context);

        assertThat(memoryStore.savedRecords).singleElement()
                .extracting(AgentMemoryRecord::content)
                .isEqualTo("second:记录这个偏好");
    }

    private static final class PreferenceFallbackMemoryStore implements AgentMemoryStore {

        @Override
        public List<AgentMemoryRecord> search(AgentMemoryQuery query) {
            if (query.query().contains("用户偏好")) {
                return List.of(memory("p1", "preference", "以后回答尽量简洁"));
            }
            return List.of(
                    memory("f1", "fact", "用户是 Java 开发者"),
                    memory("f2", "fact", "用户在做 Agent 项目"));
        }

        @Override
        public void save(List<AgentMemoryRecord> records) {
            // 当前测试只验证读取链路。
        }
    }

    private static final class CapturingMemoryStore implements AgentMemoryStore {

        private final List<AgentMemoryRecord> savedRecords = new ArrayList<>();

        @Override
        public List<AgentMemoryRecord> search(AgentMemoryQuery query) {
            return List.of();
        }

        @Override
        public void save(List<AgentMemoryRecord> records) {
            this.savedRecords.clear();
            this.savedRecords.addAll(records);
        }
    }

    @AgentMemoryPolicy("default")
    private static final class DefaultPolicy implements AgentMemoryPolicyProvider {

        @Override
        public List<AgentMemoryCandidate> extract(AgentState state, ModelGateway modelGateway) {
            return List.of(new AgentMemoryCandidate("first:" + state.getInputText(), "fact", 5));
        }
    }

    @AgentMemoryPolicy("secondary")
    private static final class SecondaryPolicy implements AgentMemoryPolicyProvider {

        @Override
        public List<AgentMemoryCandidate> extract(AgentState state, ModelGateway modelGateway) {
            return List.of(new AgentMemoryCandidate("second:" + state.getInputText(), "fact", 8));
        }
    }

    private static final class NoopModelGateway implements ModelGateway {

        @Override
        public org.dw.ai.api.model.AgentModelChatResponse chat(org.dw.ai.api.model.AgentModelChatRequest request) {
            throw new UnsupportedOperationException("当前测试不会调用 chat");
        }

        @Override
        public float[] embed(String text) {
            return new float[] {1.0f};
        }
    }

    private static AgentMemoryRecord memory(String id, String type, String content) {
        return new AgentMemoryRecord(id, "u1", "s1", content, type, 5, LocalDateTime.now(), Map.of());
    }

}
