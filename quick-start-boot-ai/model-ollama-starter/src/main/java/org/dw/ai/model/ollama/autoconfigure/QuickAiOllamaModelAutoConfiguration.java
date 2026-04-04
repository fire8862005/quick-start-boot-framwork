package org.dw.ai.model.ollama.autoconfigure;

import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.model.ollama.SpringAiOllamaModelGateway;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import quick.start.boot.json.api.JsonOperations;

/**
 * Ollama 模型自动装配。
 */
@AutoConfiguration
@ConditionalOnBean({OllamaChatModel.class, JsonOperations.class})
public class QuickAiOllamaModelAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ModelGateway.class)
    public ModelGateway modelGateway(OllamaChatModel chatModel,
                                     ObjectProvider<OllamaEmbeddingModel> embeddingModelProvider,
                                     JsonOperations jsonOperations) {
        return new SpringAiOllamaModelGateway(chatModel, embeddingModelProvider.getIfAvailable(), jsonOperations);
    }

}
