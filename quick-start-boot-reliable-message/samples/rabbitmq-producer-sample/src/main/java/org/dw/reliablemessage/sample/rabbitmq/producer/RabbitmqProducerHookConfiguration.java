package org.dw.reliablemessage.sample.rabbitmq.producer;

import org.dw.reliablemessage.rabbitmq.api.hook.RabbitmqProducerMessageHook;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ producer Hook 示例配置。
 */
@Configuration
public class RabbitmqProducerHookConfiguration {

    @Bean
    public RabbitmqProducerMessageHook sampleRabbitmqProducerMessageHook() {
        return (message, source) -> message.getMessageProperties()
            .setHeader("x-reliable-message-sample", "rabbitmq-producer-sample");
    }

}
