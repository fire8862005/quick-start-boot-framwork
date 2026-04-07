package org.dw.ai.autoconfigure.tool;

import java.util.concurrent.atomic.AtomicBoolean;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import quick.start.boot.json.api.JsonOperations;
import quick.start.boot.json.core.support.DefaultJsonOperations;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 Spring 工具候选项解析仍然不会在扫描阶段提前实例化无关 Bean。
 */
class SpringAgentToolCandidateResolverTest {

    @Test
    void shouldNotInstantiateLazyNonToolBeansWhenScanningContext() {
        LazyBeanConfiguration.LAZY_BEAN_CREATED.set(false);
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        SpringAgentToolCandidateResolver resolver = new SpringAgentToolCandidateResolver();

        try (AnnotationConfigApplicationContext applicationContext = new AnnotationConfigApplicationContext()) {
            applicationContext.register(LazyBeanConfiguration.class);
            applicationContext.refresh();

            AgentToolRegistry registry = AgentToolRegistry.fromCandidates(resolver.resolve(applicationContext),
                    jsonOperations, Validation.buildDefaultValidatorFactory().getValidator());

            assertThat(registry.descriptors())
                    .extracting(org.dw.ai.api.model.AgentToolDescriptor::name)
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
