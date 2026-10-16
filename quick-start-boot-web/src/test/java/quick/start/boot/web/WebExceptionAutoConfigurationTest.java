package quick.start.boot.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

class WebExceptionAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(WebExceptionAutoConfiguration.class));

    @Test
    void requiresExplicitOptIn() {
        runner.run(context -> assertThat(context).doesNotHaveBean(GlobalWebExceptionHandler.class));
        runner.withPropertyValues("quick.start.boot.web.exception-handling.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(GlobalWebExceptionHandler.class));
        runner.withPropertyValues("quick.start.boot.web.exception-handling.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(GlobalWebExceptionHandler.class));
    }

    @Test
    void backsOffForApplicationHandler() {
        runner.withPropertyValues("quick.start.boot.web.exception-handling.enabled=true")
            .withBean("applicationHandler", GlobalWebExceptionHandler.class, GlobalWebExceptionHandler::new)
            .run(context -> {
                assertThat(context).hasSingleBean(GlobalWebExceptionHandler.class);
                assertThat(context.getBean(GlobalWebExceptionHandler.class))
                    .isSameAs(context.getBean("applicationHandler"));
            });
    }

    @Test
    void doesNotActivateOutsideServletApplication() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(WebExceptionAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.web.exception-handling.enabled=true")
            .run(context -> assertThat(context).doesNotHaveBean(GlobalWebExceptionHandler.class));
    }

    @Test
    void autoConfiguredAdviceHandlesRealMvcDispatch() {
        runner.withUserConfiguration(MvcConfiguration.class)
            .withBean(GlobalWebExceptionHandlerTest.TestController.class)
            .withPropertyValues("quick.start.boot.web.exception-handling.enabled=true")
            .run(context -> MockMvcBuilders.webAppContextSetup(context)
                .build()
                .perform(get("/business"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("10001")));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class MvcConfiguration {

    }

}
