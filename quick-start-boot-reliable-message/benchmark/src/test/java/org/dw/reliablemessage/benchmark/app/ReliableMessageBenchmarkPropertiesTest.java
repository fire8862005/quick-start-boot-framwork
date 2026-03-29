package org.dw.reliablemessage.benchmark.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * benchmark 属性绑定测试。
 */
class ReliableMessageBenchmarkPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of())
            .withUserConfiguration(BenchmarkPropertiesConfiguration.class);

    @Test
    void shouldBindValidBenchmarkProperties() {
        contextRunner.withPropertyValues(
                        "quick.reliable-message.benchmark.topic=benchmark-topic",
                        "quick.reliable-message.benchmark.group=benchmark-group",
                        "quick.reliable-message.benchmark.listener-concurrency=2"
                )
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    ReliableMessageBenchmarkProperties properties = context.getBean(ReliableMessageBenchmarkProperties.class);
                    assertThat(properties.getTopic()).isEqualTo("benchmark-topic");
                    assertThat(properties.getGroup()).isEqualTo("benchmark-group");
                    assertThat(properties.getListenerConcurrency()).isEqualTo(2);
                });
    }

    @Test
    void shouldRejectBlankTopic() {
        ReliableMessageBenchmarkProperties properties = new ReliableMessageBenchmarkProperties();
        assertThatThrownBy(() -> properties.setTopic(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("quick.reliable-message.benchmark.topic")
                .hasMessageContaining("不能为空");
    }

    @Test
    void shouldRejectBlankGroup() {
        ReliableMessageBenchmarkProperties properties = new ReliableMessageBenchmarkProperties();
        assertThatThrownBy(() -> properties.setGroup(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("quick.reliable-message.benchmark.group")
                .hasMessageContaining("不能为空");
    }

    @Test
    void shouldRejectNonPositiveListenerConcurrency() {
        ReliableMessageBenchmarkProperties properties = new ReliableMessageBenchmarkProperties();
        assertThatThrownBy(() -> properties.setListenerConcurrency(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("quick.reliable-message.benchmark.listener-concurrency")
                .hasMessageContaining("必须大于 0");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ReliableMessageBenchmarkProperties.class)
    static class BenchmarkPropertiesConfiguration {
    }
}
