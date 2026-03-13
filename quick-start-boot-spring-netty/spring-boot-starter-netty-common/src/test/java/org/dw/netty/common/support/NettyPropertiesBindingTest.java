package org.dw.netty.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class NettyPropertiesBindingTest {

    @Test
    void shouldBindCoreExtensionAndOpsProperties() {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "netty.protocol", "json",
                "netty.connection.mode", "DISTRIBUTED",
                "netty.metrics.enabled", "true",
                "netty.health-check-enabled", "false",
                "netty.idle-time.reader", "45"
        )));

        NettyProperties properties = Binder.get(environment)
                .bind("netty", Bindable.of(NettyProperties.class))
                .orElseThrow(() -> new IllegalStateException("NettyProperties 绑定失败"));

        assertThat(properties.getProtocol()).isEqualTo("json");
        assertThat(properties.getConnection().getMode())
                .isEqualTo(NettyProperties.ConnectionProperties.ConnectionMode.DISTRIBUTED);
        assertThat(properties.getMetrics().isEnabled()).isTrue();
        assertThat(properties.isHealthCheckEnabled()).isFalse();
        assertThat(properties.getIdleTime().getReader()).isEqualTo(45);
    }
}
