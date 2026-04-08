package org.dw.ai.model.openai.autoconfigure;

import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.model.openai.SpringAiOpenAiModelGateway;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import quick.start.boot.json.api.JsonOperations;

/**
 * OpenAI-compatible 模型自动装配。
 */
@AutoConfiguration(after = {OpenAiChatAutoConfiguration.class, OpenAiEmbeddingAutoConfiguration.class})
public class QuickAiOpenAiModelAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean({ModelGateway.class, StreamingModelGateway.class})
    public SpringAiOpenAiModelGateway modelGateway(OpenAiChatModel chatModel,
                                                   ObjectProvider<OpenAiEmbeddingModel> embeddingModelProvider,
                                                   JsonOperations jsonOperations) {
        return new SpringAiOpenAiModelGateway(chatModel, embeddingModelProvider.getIfAvailable(), jsonOperations);
    }

}
