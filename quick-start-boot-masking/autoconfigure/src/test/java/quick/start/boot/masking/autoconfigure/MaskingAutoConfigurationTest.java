package quick.start.boot.masking.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.aop.framework.ProxyFactory;

import quick.start.boot.masking.api.MaskingContext;
import quick.start.boot.masking.api.MaskingEngine;
import quick.start.boot.masking.api.MaskingPolicy;
import quick.start.boot.masking.api.MaskingStrategy;
import quick.start.boot.masking.core.builtin.AlwaysMaskingPolicy;
import quick.start.boot.masking.core.builtin.MobilePhoneMaskingStrategy;
import quick.start.boot.masking.jackson.MaskingJacksonModule;
import quick.start.boot.masking.jackson.annotation.Mask;
import quick.start.boot.json.autoconfigure.JsonAutoConfiguration;

class MaskingAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(MaskingAutoConfiguration.class, JsonAutoConfiguration.class,
                JacksonAutoConfiguration.class));

    @Test
    void shouldRegisterDefaultsAndMaskWithObjectMapper() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MaskingEngine.class);
            assertThat(context).hasSingleBean(MaskingJacksonModule.class);
            assertThat(context).hasSingleBean(AlwaysMaskingPolicy.class);
            assertThat(context).hasSingleBean(MobilePhoneMaskingStrategy.class);
            String json = context.getBean(ObjectMapper.class).writeValueAsString(new PhonePayload("13512345678"));
            assertThat(json).isEqualTo("{\"mobile\":\"135****5678\"}");
        });
    }

    @Test
    void shouldRespectCustomEngineAndBuiltinBean() {
        contextRunner.withUserConfiguration(CustomDefaults.class).run(context -> {
            assertThat(context.getBean(MaskingEngine.class)).isSameAs(context.getBean("customMaskingEngine"));
            assertThat(context.getBean(MobilePhoneMaskingStrategy.class))
                .isSameAs(context.getBean("customMobilePhoneMaskingStrategy"));
        });
    }

    @Test
    void shouldCollectCustomStrategyAndPolicy() {
        contextRunner.withUserConfiguration(CustomComponents.class).run(context -> {
            String json = context.getBean(ObjectMapper.class).writeValueAsString(new CustomPayload("source"));
            assertThat(json).isEqualTo("{\"value\":\"custom\"}");
        });
    }

    @Test
    void shouldResolveProxiedCustomComponentsByTargetType() {
        contextRunner.withUserConfiguration(ProxiedComponents.class).run(context -> {
            String json = context.getBean(ObjectMapper.class).writeValueAsString(new CustomPayload("source"));
            assertThat(json).isEqualTo("{\"value\":\"custom\"}");
        });
    }

    @Test
    void shouldExposeAutoConfigurationImports() {
        assertThat(Thread.currentThread()
            .getContextClassLoader()
            .getResource("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports"))
            .isNotNull();
    }

    record PhonePayload(@Mask(strategy = MobilePhoneMaskingStrategy.class) String mobile) {
    }

    record CustomPayload(@Mask(strategy = CustomStrategy.class, policy = CustomPolicy.class) String value) {
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomDefaults {

        @Bean("customMaskingEngine")
        MaskingEngine customMaskingEngine() {
            return request -> request.context().value();
        }

        @Bean("customMobilePhoneMaskingStrategy")
        MobilePhoneMaskingStrategy customMobilePhoneMaskingStrategy() {
            return new MobilePhoneMaskingStrategy();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class CustomComponents {

        @Bean
        CustomStrategy customStrategy() {
            return new CustomStrategy();
        }

        @Bean
        CustomPolicy customPolicy() {
            return new CustomPolicy();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class ProxiedComponents {

        @Bean
        MaskingStrategy proxiedStrategy() {
            ProxyFactory factory = new ProxyFactory(new CustomStrategy());
            factory.setProxyTargetClass(false);
            return (MaskingStrategy) factory.getProxy();
        }

        @Bean
        MaskingPolicy proxiedPolicy() {
            ProxyFactory factory = new ProxyFactory(new CustomPolicy());
            factory.setProxyTargetClass(false);
            return (MaskingPolicy) factory.getProxy();
        }

    }

    static final class CustomStrategy implements MaskingStrategy {

        @Override
        public String mask(String value) {
            return "custom";
        }

    }

    static final class CustomPolicy implements MaskingPolicy {

        @Override
        public boolean shouldMask(MaskingContext context) {
            return true;
        }

    }

}
