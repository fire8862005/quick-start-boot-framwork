package org.dw.reliablemessage.autoconfigure;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.util.ClassUtils;

/**
 * provider 约束校验器。
 * <p>
 * 当前框架约束同一应用至多接入一个 reliable-message provider。
 * 如果同时接入 Kafka 和 Pulsar，自动装配阶段直接失败，避免后续 sender/binder
 * 因为 {@code @ConditionalOnMissingBean} 静默只命中其中一个实现，形成隐式错配。
 */
public class ReliableMessageProviderConstraintValidator implements SmartInitializingSingleton {

    private static final Map<String, List<String>> PROVIDER_INFRASTRUCTURE_TYPES = new LinkedHashMap<>();

    static {
        PROVIDER_INFRASTRUCTURE_TYPES.put("kafka", List.of(
                "org.springframework.kafka.core.KafkaTemplate",
                "org.springframework.kafka.core.ProducerFactory",
                "org.springframework.kafka.core.ConsumerFactory"
        ));
        PROVIDER_INFRASTRUCTURE_TYPES.put("pulsar", List.of(
                "org.springframework.pulsar.core.PulsarTemplate",
                "org.springframework.pulsar.core.PulsarProducerFactory",
                "org.springframework.pulsar.core.PulsarConsumerFactory"
        ));
        PROVIDER_INFRASTRUCTURE_TYPES.put("rabbitmq", List.of(
                "org.springframework.amqp.rabbit.core.RabbitTemplate",
                "org.springframework.amqp.rabbit.connection.ConnectionFactory"
        ));
        PROVIDER_INFRASTRUCTURE_TYPES.put("rocketmq", List.of(
                "org.apache.rocketmq.spring.core.RocketMQTemplate",
                "org.apache.rocketmq.spring.autoconfigure.RocketMQProperties"
        ));
    }

    private final ApplicationContext applicationContext;

    public ReliableMessageProviderConstraintValidator(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Set<String> activeProviders = detectActiveProviders();
        if (activeProviders.size() > 1) {
            throw new ReliableMessageConfigurationException("同一应用至多接入一个 provider，当前检测到: "
                    + String.join(", ", activeProviders) + "。请只保留一种 provider starter 与基础设施 Bean。");
        }
    }

    private Set<String> detectActiveProviders() {
        Set<String> activeProviders = new LinkedHashSet<>();
        PROVIDER_INFRASTRUCTURE_TYPES.forEach((provider, candidates) -> {
            if (candidates.stream().anyMatch(this::hasBeanOfType)) {
                activeProviders.add(provider);
            }
        });
        return activeProviders;
    }

    private boolean hasBeanOfType(String className) {
        if (!ClassUtils.isPresent(className, applicationContext.getClassLoader())) {
            return false;
        }
        Class<?> beanType = ClassUtils.resolveClassName(className, applicationContext.getClassLoader());
        return applicationContext.getBeanNamesForType(beanType, false, false).length > 0;
    }
}
