package org.dw.ai.core.tool;

import java.util.concurrent.atomic.AtomicBoolean;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import quick.start.boot.json.api.JsonOperations;
import quick.start.boot.json.core.support.DefaultJsonOperations;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证工具注册表不会在扫描阶段提前实例化无关 Bean。
 */
class AgentToolRegistryTest {

    @Test
    void shouldNotInstantiateLazyNonToolBeansWhenScanningContext() {
        LazyBeanConfiguration.LAZY_BEAN_CREATED.set(false);
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());

        try (AnnotationConfigApplicationContext applicationContext = new AnnotationConfigApplicationContext()) {
            applicationContext.register(LazyBeanConfiguration.class);
            applicationContext.refresh();

            AgentToolRegistry registry = new AgentToolRegistry(applicationContext, jsonOperations,
                    Validation.buildDefaultValidatorFactory().getValidator());

            assertThat(registry.descriptors())
                    .extracting(AgentToolDescriptor::name)
                    .containsExactly("echoTool");
            assertThat(LazyBeanConfiguration.LAZY_BEAN_CREATED.get()).isFalse();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class LazyBeanConfiguration {

        private static final AtomicBoolean LAZY_BEAN_CREATED = new AtomicBoolean(false);

        @Bean
        @Lazy
        ExplodingBean explodingBean() {
            LAZY_BEAN_CREATED.set(true);
            return new ExplodingBean();
        }

        @Bean
        ToolBean toolBean() {
            return new ToolBean();
        }
    }

    static class ExplodingBean {
    }

    static class ToolBean {

        @AgentTool(name = "echoTool", description = "回显工具")
        public String echo() {
            return "ok";
        }
    }

}
