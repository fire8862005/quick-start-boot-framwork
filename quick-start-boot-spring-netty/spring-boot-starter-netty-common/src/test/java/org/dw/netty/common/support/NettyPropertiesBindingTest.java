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
        environment.getPropertySources().addFirst(new MapPropertySource("test", Map.ofEntries(
                Map.entry("netty.protocol.name", "json"),
                Map.entry("netty.protocol.http-max-content-length", "2KB"),
                Map.entry("netty.protocol.string-max-frame-length", "4KB"),
                Map.entry("netty.protocol.json-max-frame-length", "3KB"),
                Map.entry("netty.protocol.protobuf-max-frame-length", "6KB"),
                Map.entry("netty.protocol.binary-max-frame-length", "5KB"),
                Map.entry("netty.connection.mode", "DISTRIBUTED"),
                Map.entry("netty.connection.redis.key-prefix", "demo-netty"),
                Map.entry("netty.connection.redis.connection-ttl", "30m"),
                Map.entry("netty.connection.redis.node-ttl", "45m"),
                Map.entry("netty.connection.redis.scan-count", "200"),
                Map.entry("netty.metrics.enabled", "true"),
                Map.entry("netty.health-check-enabled", "false"),
                Map.entry("netty.idle-time.reader", "45")
        )));

        NettyProperties properties = Binder.get(environment)
                .bind("netty", Bindable.of(NettyProperties.class))
                .orElseThrow(() -> new IllegalStateException("NettyProperties 绑定失败"));

        assertThat(properties.getProtocol().getName()).isEqualTo("json");
        assertThat(properties.getProtocol().getHttpMaxContentLength().toBytes()).isEqualTo(2048);
        assertThat(properties.getProtocol().getStringMaxFrameLength().toBytes()).isEqualTo(4096);
        assertThat(properties.getProtocol().getJsonMaxFrameLength().toBytes()).isEqualTo(3072);
        assertThat(properties.getProtocol().getProtobufMaxFrameLength().toBytes()).isEqualTo(6144);
        assertThat(properties.getProtocol().getBinaryMaxFrameLength().toBytes()).isEqualTo(5120);
        assertThat(properties.getConnection().getMode())
                .isEqualTo(NettyProperties.ConnectionProperties.ConnectionMode.DISTRIBUTED);
        assertThat(properties.getConnection().getRedis().getKeyPrefix()).isEqualTo("demo-netty");
        assertThat(properties.getConnection().getRedis().getConnectionTtl().toMinutes()).isEqualTo(30);
        assertThat(properties.getConnection().getRedis().getNodeTtl().toMinutes()).isEqualTo(45);
        assertThat(properties.getConnection().getRedis().getScanCount()).isEqualTo(200);
        assertThat(properties.getMetrics().isEnabled()).isTrue();
        assertThat(properties.isHealthCheckEnabled()).isFalse();
        assertThat(properties.getIdleTime().getReader()).isEqualTo(45);
    }
}
