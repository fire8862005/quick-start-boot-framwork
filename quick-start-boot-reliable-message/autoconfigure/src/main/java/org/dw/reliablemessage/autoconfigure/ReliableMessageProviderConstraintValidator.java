package org.dw.reliablemessage.autoconfigure;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.core.transport.MessageTransportConsumerBinder;
import org.dw.reliablemessage.core.transport.MessageTransportSender;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;

/**
 * provider 约束校验器。
 * <p>
 * 当前框架约束同一应用至多接入一个 reliable-message provider。
 * 这里仅检查 reliable-message 自己的 transport SPI Bean，不扫描 KafkaTemplate、RabbitTemplate
 * 等底层基础设施，避免业务自用 MQ 客户端导致 provider 误判。
 */
public class ReliableMessageProviderConstraintValidator implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;

    public ReliableMessageProviderConstraintValidator(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Set<String> activeProviders = detectActiveProviders();
        if (activeProviders.size() > 1) {
            throw new ReliableMessageConfigurationException("同一应用至多接入一个 provider，当前检测到: "
                    + String.join(", ", activeProviders) + "。请只保留一种 reliable-message provider starter。");
        }
    }

    private Set<String> detectActiveProviders() {
        Set<String> activeProviders = new LinkedHashSet<>();
        applicationContext.getBeansOfType(MessageTransportSender.class, false, false)
                .values()
                .forEach(sender -> addProvider(activeProviders, sender.provider()));
        applicationContext.getBeansOfType(MessageTransportConsumerBinder.class, false, false)
                .values()
                .forEach(binder -> addProvider(activeProviders, binder.provider()));
        return activeProviders;
    }

    private void addProvider(Set<String> activeProviders, String provider) {
        if (!StringUtils.hasText(provider)) {
            throw new ReliableMessageConfigurationException("reliable-message transport provider 标识不能为空。");
        }
        activeProviders.add(provider.trim());
    }
}
