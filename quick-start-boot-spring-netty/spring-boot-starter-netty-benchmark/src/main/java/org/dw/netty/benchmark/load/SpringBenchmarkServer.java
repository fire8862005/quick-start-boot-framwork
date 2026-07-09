package org.dw.netty.benchmark.load;

import java.util.HashMap;
import java.util.Map;

import org.dw.netty.benchmark.BenchmarkScenario;
import org.dw.netty.benchmark.app.NettyBenchmarkApplication;
import org.dw.netty.core.server.NettyServer;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * benchmark 服务器句柄。
 */
public class SpringBenchmarkServer implements AutoCloseable {

    private final ConfigurableApplicationContext applicationContext;
    private final NettyServer nettyServer;
    private final MeterRegistry meterRegistry;

    private SpringBenchmarkServer(ConfigurableApplicationContext applicationContext,
                                  NettyServer nettyServer,
                                  MeterRegistry meterRegistry) {
        this.applicationContext = applicationContext;
        this.nettyServer = nettyServer;
        this.meterRegistry = meterRegistry;
    }

    public static SpringBenchmarkServer start(BenchmarkScenario scenario) {
        Map<String, Object> properties = new HashMap<>();
        properties.put("spring.main.web-application-type", "none");
        properties.put("spring.autoconfigure.exclude", "org.redisson.spring.starter.RedissonAutoConfigurationV2");
        properties.put("netty.enabled", true);
        properties.put("netty.protocol.name", scenario.protocol().propertyValue());
        properties.put("netty.server.host", "127.0.0.1");
        properties.put("netty.server.port", 0);
        properties.put("netty.server.boss-threads", scenario.bossThreads());
        properties.put("netty.server.worker-threads", scenario.workerThreads());
        properties.put("netty.server.epoll-enabled", false);
        properties.put("netty.business-threads", scenario.businessThreads());
        properties.put("netty.metrics.enabled", true);
        properties.put("netty.logging.enabled", false);
        properties.put("netty.health-check-enabled", false);
        properties.put("netty.outbound.logging.enabled", true);
        properties.put("netty.outbound.interceptor.enabled", false);
        properties.put("benchmark.mode", scenario.mode().propertyValue());

        ConfigurableApplicationContext context = new SpringApplicationBuilder(NettyBenchmarkApplication.class)
                .web(WebApplicationType.NONE)
                .properties(properties)
                .run();
        return new SpringBenchmarkServer(
                context,
                context.getBean(NettyServer.class),
                context.getBean(MeterRegistry.class));
    }

    public String host() {
        return nettyServer.getHost();
    }

    public int port() {
        return nettyServer.getPort();
    }

    public MeterRegistry meterRegistry() {
        return meterRegistry;
    }

    @Override
    public void close() {
        applicationContext.close();
    }
}
