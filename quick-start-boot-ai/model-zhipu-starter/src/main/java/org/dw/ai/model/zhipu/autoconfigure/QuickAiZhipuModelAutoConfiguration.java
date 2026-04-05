package org.dw.ai.model.zhipu.autoconfigure;

import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.model.zhipu.SpringAiZhipuModelGateway;
import org.springframework.ai.model.zhipuai.autoconfigure.ZhiPuAiChatAutoConfiguration;
import org.springframework.ai.model.zhipuai.autoconfigure.ZhiPuAiEmbeddingAutoConfiguration;
import org.springframework.ai.zhipuai.ZhiPuAiChatModel;
import org.springframework.ai.zhipuai.ZhiPuAiEmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import quick.start.boot.json.api.JsonOperations;

/**
 * 智谱模型自动装配。
 */
@AutoConfiguration(after = {ZhiPuAiChatAutoConfiguration.class, ZhiPuAiEmbeddingAutoConfiguration.class})
public class QuickAiZhipuModelAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ModelGateway.class)
    public ModelGateway modelGateway(ZhiPuAiChatModel chatModel,
                                     ObjectProvider<ZhiPuAiEmbeddingModel> embeddingModelProvider,
                                     JsonOperations jsonOperations) {
        return new SpringAiZhipuModelGateway(chatModel, embeddingModelProvider.getIfAvailable(), jsonOperations);
    }

}
