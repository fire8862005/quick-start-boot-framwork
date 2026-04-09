package org.dw.ai.model.dashscope;

import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.model.openai.autoconfigure.QuickAiOpenAiModelAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * DashScope Starter 复用 OpenAI-compatible 网关的能力证明。
 * <p>
 * 本模块不单独提供网关实现，而是通过依赖 openai starter 暴露其流式能力。
 */
class DashscopeStreamingReuseTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QuickAiOpenAiModelAutoConfiguration.class))
            .withBean(OpenAiChatModel.class, () -> mock(OpenAiChatModel.class))
            .withBean(JsonOperations.class, () -> mock(JsonOperations.class));

    @Test
    void shouldExposeStreamingModelGatewayThroughOpenAiCompatibleReusePath() {
        this.contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ModelGateway.class);
            assertThat(context).hasSingleBean(StreamingModelGateway.class);

            ModelGateway modelGateway = context.getBean(ModelGateway.class);
            StreamingModelGateway streamingModelGateway = context.getBean(StreamingModelGateway.class);
            assertThat(modelGateway).isSameAs(streamingModelGateway);
        });
    }
}

