package org.dw.netty.benchmark.micro;

import java.nio.file.Files;
import java.nio.file.Path;

import org.openjdk.jmh.results.format.ResultFormatType;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

/**
 * JMH 微基准入口。
 */
public final class MicroBenchmarkMain {

    private MicroBenchmarkMain() {
    }

    public static void main(String[] args) throws Exception {
        Path outputDirectory = Path.of("quick-start-boot-spring-netty", "spring-boot-starter-netty-benchmark", "target", "benchmark-reports");
        Files.createDirectories(outputDirectory);
        Options options = new OptionsBuilder()
                .include("org.dw.netty.benchmark.micro.*")
                .result(outputDirectory.resolve("micro-benchmark.json").toString())
                .resultFormat(ResultFormatType.JSON)
                .forks(1)
                .build();
        new Runner(options).run();
    }
}
