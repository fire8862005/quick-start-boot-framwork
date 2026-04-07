package org.dw.ai.autoconfigure;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.port.AgentEventSubscriptionRegistry;
import org.dw.ai.api.port.AgentObserver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

/**
 * Observer 自动装配边界测试。
 */
class QuickAiObserverAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QuickAiAutoConfiguration.class))
            .withBean(JsonOperations.class, () -> mock(JsonOperations.class));

    @Test
    void shouldCreateCompositeObserverAndRegistryByDefault() {
        this.contextRunner.run(context -> {
            assertThat(context).hasSingleBean(AgentObserver.class);
            assertThat(context).hasSingleBean(AgentEventSubscriptionRegistry.class);
            assertThat(context.getBean(AgentObserver.class)).isSameAs(context.getBean(AgentEventSubscriptionRegistry.class));
        });
    }

    @Test
    void shouldBackOffDefaultObserverWhenCustomObserverProvided() {
        this.contextRunner
                .withBean("customObserver", AgentObserver.class, CustomAgentObserver::new)
                .run(context -> {
                    assertThat(context).hasSingleBean(AgentObserver.class);
                    assertThat(context.getBean(AgentObserver.class)).isInstanceOf(CustomAgentObserver.class);
                    assertThat(context).hasSingleBean(AgentEventSubscriptionRegistry.class);
                    assertThatCode(() -> context.getBean(AgentEventSubscriptionRegistry.class)
                            .registerListener(event -> true, event -> {
                            }).close()).doesNotThrowAnyException();
                });
    }

    static class CustomAgentObserver implements AgentObserver {

        @Override
        public void observe(AgentEvent event) {
            // 自定义 observer 只验证装配边界，不做额外行为。
        }
    }

}
