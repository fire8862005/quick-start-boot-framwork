package org.dw.reliablemessage.sample.rocketmq.producer;

import org.dw.reliablemessage.rocketmq.api.hook.RocketmqProducerMessageHook;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RocketMQ producer Hook 示例配置。
 */
@Configuration
public class RocketmqProducerHookConfiguration {

    @Bean
    public RocketmqProducerMessageHook sampleRocketmqProducerMessageHook() {
        return (message, source) -> message.putUserProperty("x-reliable-message-sample", "rocketmq-producer-sample");
    }

}
