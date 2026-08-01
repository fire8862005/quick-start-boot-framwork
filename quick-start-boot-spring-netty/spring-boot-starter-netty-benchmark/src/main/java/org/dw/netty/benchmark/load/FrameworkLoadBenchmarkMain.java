package org.dw.netty.benchmark.load;

import java.nio.file.Path;

import org.dw.netty.benchmark.BenchmarkScenario;

/**
 * 集成压测本地入口。
 */
public final class FrameworkLoadBenchmarkMain {

    private FrameworkLoadBenchmarkMain() {
    }

    public static void main(String[] args) throws Exception {
        int cpuCores = Runtime.getRuntime().availableProcessors();
        FrameworkBenchmarkScenarioRunner runner = new FrameworkBenchmarkScenarioRunner();
        Path outputDirectory = Path.of("quick-start-boot-spring-netty", "spring-boot-starter-netty-benchmark", "target",
                "benchmark-reports");
        for (BenchmarkScenario scenario : BenchmarkScenario.defaultMatrix(cpuCores)) {
            BenchmarkScenario resultScenario = scenario;
            System.out.println("运行 benchmark 场景: " + resultScenario.scenarioId());
            runner.run(resultScenario, outputDirectory);
        }
    }

}
