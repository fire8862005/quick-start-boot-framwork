package org.dw.cache.benchmark;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SingleFlightBenchmarkSupportTest {

    @Test
    void 同一批并发请求应只回源一次并清理运行中记录() {
        try (SingleFlightBenchmarkSupport support = new SingleFlightBenchmarkSupport(16)) {
            SingleFlightBenchmarkSupport.Result result = support.runWave();

            assertThat(result.loaderCount()).isEqualTo(1);
            assertThat(result.inflightCount()).isZero();
            assertThat(result.reusedCount()).isEqualTo(15);
        }
    }

}
