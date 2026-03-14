package org.dw.netty.benchmark.load;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.dw.netty.benchmark.BenchmarkMode;
import org.dw.netty.benchmark.BenchmarkProtocol;
import org.dw.netty.benchmark.BenchmarkResult;
import org.dw.netty.benchmark.BenchmarkScenario;
import org.junit.jupiter.api.Test;

class FrameworkBenchmarkSmokeTest {

    private final FrameworkBenchmarkScenarioRunner runner = new FrameworkBenchmarkScenarioRunner();

    @Test
    void shouldRunJsonCommandSmokeScenario() throws Exception {
        BenchmarkResult result = runner.run(
                BenchmarkScenario.smoke(BenchmarkProtocol.JSON, BenchmarkMode.COMMAND),
                Path.of("quick-start-boot-spring-netty", "spring-boot-starter-netty-benchmark", "target", "benchmark-reports"));

        assertThat(result.sentMessages()).isGreaterThan(0);
        assertThat(result.errorCount()).isEqualTo(0);
    }

    @Test
    void shouldRunJsonRequestSmokeScenario() throws Exception {
        BenchmarkResult result = runner.run(
                BenchmarkScenario.smoke(BenchmarkProtocol.JSON, BenchmarkMode.REQUEST),
                Path.of("quick-start-boot-spring-netty", "spring-boot-starter-netty-benchmark", "target", "benchmark-reports"));

        assertThat(result.completedMessages()).isGreaterThan(0);
        assertThat(result.errorCount()).isEqualTo(0);
    }

    @Test
    void shouldRunStringCommandSmokeScenario() throws Exception {
        BenchmarkResult result = runner.run(
                BenchmarkScenario.smoke(BenchmarkProtocol.STRING, BenchmarkMode.COMMAND),
                Path.of("quick-start-boot-spring-netty", "spring-boot-starter-netty-benchmark", "target", "benchmark-reports"));

        assertThat(result.sentMessages()).isGreaterThan(0);
        assertThat(result.errorCount()).isEqualTo(0);
    }

    @Test
    void shouldRunStringRequestSmokeScenario() throws Exception {
        BenchmarkResult result = runner.run(
                BenchmarkScenario.smoke(BenchmarkProtocol.STRING, BenchmarkMode.REQUEST),
                Path.of("quick-start-boot-spring-netty", "spring-boot-starter-netty-benchmark", "target", "benchmark-reports"));

        assertThat(result.completedMessages()).isGreaterThan(0);
        assertThat(result.errorCount()).isEqualTo(0);
    }
}
