package org.dw.cache.benchmark;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CacheGatewayBenchmarkSupportTest {

    @Test
    void 本地夹具应通过三种公共入口读取同一预热值() {
        try (CacheGatewayBenchmarkSupport support = CacheGatewayBenchmarkSupport.local()) {
            assertThat(support.syncGet()).contains("benchmark-value");
            assertThat(support.asyncGet().toCompletableFuture().join()).contains("benchmark-value");
            assertThat(support.reactiveGet().block()).isEqualTo("benchmark-value");
        }
    }

}
