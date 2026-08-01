package quick.start.boot.masking.autoconfigure;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.aop.support.AopUtils;

import quick.start.boot.masking.api.MaskingEngine;
import quick.start.boot.masking.api.MaskingPolicy;
import quick.start.boot.masking.api.MaskingStrategy;
import quick.start.boot.masking.api.exception.MaskingConfigurationException;
import quick.start.boot.masking.core.DefaultMaskingEngine;
import quick.start.boot.masking.core.builtin.AddressMaskingStrategy;
import quick.start.boot.masking.core.builtin.AlwaysMaskingPolicy;
import quick.start.boot.masking.core.builtin.BankCardMaskingStrategy;
import quick.start.boot.masking.core.builtin.CarLicenseMaskingStrategy;
import quick.start.boot.masking.core.builtin.ChineseNameMaskingStrategy;
import quick.start.boot.masking.core.builtin.EmailMaskingStrategy;
import quick.start.boot.masking.core.builtin.EmptyStringMaskingStrategy;
import quick.start.boot.masking.core.builtin.FirstCharacterMaskingStrategy;
import quick.start.boot.masking.core.builtin.FixedPhoneMaskingStrategy;
import quick.start.boot.masking.core.builtin.IdCardMaskingStrategy;
import quick.start.boot.masking.core.builtin.Ipv4MaskingStrategy;
import quick.start.boot.masking.core.builtin.Ipv6MaskingStrategy;
import quick.start.boot.masking.core.builtin.MobilePhoneMaskingStrategy;
import quick.start.boot.masking.core.builtin.NullMaskingStrategy;
import quick.start.boot.masking.core.builtin.PasswordMaskingStrategy;
import quick.start.boot.masking.core.builtin.UserIdMaskingStrategy;
import quick.start.boot.masking.jackson.MaskingJacksonModule;

/**
 * 数据掩码模块自动配置。
 */
@AutoConfiguration(before = JacksonAutoConfiguration.class)
public class MaskingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public IdCardMaskingStrategy idCardMaskingStrategy() {
        return new IdCardMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public MobilePhoneMaskingStrategy mobilePhoneMaskingStrategy() {
        return new MobilePhoneMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public AddressMaskingStrategy addressMaskingStrategy() {
        return new AddressMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public EmailMaskingStrategy emailMaskingStrategy() {
        return new EmailMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public BankCardMaskingStrategy bankCardMaskingStrategy() {
        return new BankCardMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public ChineseNameMaskingStrategy chineseNameMaskingStrategy() {
        return new ChineseNameMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public FixedPhoneMaskingStrategy fixedPhoneMaskingStrategy() {
        return new FixedPhoneMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public UserIdMaskingStrategy userIdMaskingStrategy() {
        return new UserIdMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public PasswordMaskingStrategy passwordMaskingStrategy() {
        return new PasswordMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public Ipv4MaskingStrategy ipv4MaskingStrategy() {
        return new Ipv4MaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public Ipv6MaskingStrategy ipv6MaskingStrategy() {
        return new Ipv6MaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public CarLicenseMaskingStrategy carLicenseMaskingStrategy() {
        return new CarLicenseMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public FirstCharacterMaskingStrategy firstCharacterMaskingStrategy() {
        return new FirstCharacterMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public EmptyStringMaskingStrategy emptyStringMaskingStrategy() {
        return new EmptyStringMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public NullMaskingStrategy nullMaskingStrategy() {
        return new NullMaskingStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public AlwaysMaskingPolicy alwaysMaskingPolicy() {
        return new AlwaysMaskingPolicy();
    }

    @Bean
    @ConditionalOnMissingBean
    public MaskingEngine maskingEngine(List<MaskingStrategy> strategies, List<MaskingPolicy> policies) {
        // 在上下文启动阶段冻结组件索引，重复注册会立即失败而不会延迟到请求执行阶段。
        return new DefaultMaskingEngine(indexStrategies(strategies), indexPolicies(policies));
    }

    @Bean
    @ConditionalOnMissingBean
    public MaskingJacksonModule maskingJacksonModule(MaskingEngine maskingEngine) {
        return new MaskingJacksonModule(maskingEngine);
    }

    private Map<Class<? extends MaskingStrategy>, MaskingStrategy> indexStrategies(List<MaskingStrategy> components) {
        Map<Class<? extends MaskingStrategy>, MaskingStrategy> result = new LinkedHashMap<>();
        for (MaskingStrategy component : components) {
            @SuppressWarnings("unchecked")
            Class<? extends MaskingStrategy> type = (Class<? extends MaskingStrategy>) AopUtils
                .getTargetClass(component);
            if (result.putIfAbsent(type, component) != null) {
                throw new MaskingConfigurationException("数据掩码策略重复注册：" + type.getName());
            }
        }
        return result;
    }

    private Map<Class<? extends MaskingPolicy>, MaskingPolicy> indexPolicies(List<MaskingPolicy> components) {
        Map<Class<? extends MaskingPolicy>, MaskingPolicy> result = new LinkedHashMap<>();
        for (MaskingPolicy component : components) {
            @SuppressWarnings("unchecked")
            Class<? extends MaskingPolicy> type = (Class<? extends MaskingPolicy>) AopUtils.getTargetClass(component);
            if (result.putIfAbsent(type, component) != null) {
                throw new MaskingConfigurationException("数据掩码决策器重复注册：" + type.getName());
            }
        }
        return result;
    }

}
