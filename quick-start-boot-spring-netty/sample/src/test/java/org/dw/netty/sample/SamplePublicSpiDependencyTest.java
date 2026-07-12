package org.dw.netty.sample;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Sample 公开 SPI 依赖边界测试。
 * <p>
 * 约束 Sample 主源码和协议冒烟测试不得再直接依赖框架内部实现包。
 */
class SamplePublicSpiDependencyTest {

    private static final List<String> FORBIDDEN_IMPORT_PREFIXES = List.of(
            "import org.dw.netty." + "common.",
            "import org.dw.netty." + "core.");

    @Test
    void shouldOnlyDependOnPublicApiPackagesInSampleMainSources() throws IOException {
        List<Path> checkedSources = List.of(Path.of("src", "main", "java"));
        List<String> forbiddenImports = collectForbiddenImports(checkedSources);

        assertThat(forbiddenImports).isEmpty();
    }

    @Test
    void shouldOnlyDependOnPublicApiPackagesInProtocolSmokeTests() throws IOException {
        List<Path> checkedTests = List.of(
                Path.of("src", "test", "java", "org", "dw", "netty", "sample", "SampleCustomProtocolProfileTest.java"),
                Path.of("src", "test", "java", "org", "dw", "netty", "sample", "SampleStringProtocolProfileTest.java"),
                Path.of("src", "test", "java", "org", "dw", "netty", "sample", "SampleBinaryProtocolProfileTest.java"),
                Path.of("src", "test", "java", "org", "dw", "netty", "sample", "SampleProtobufProtocolProfileTest.java"));

        List<String> forbiddenImports = collectForbiddenImports(checkedTests);

        assertThat(forbiddenImports).isEmpty();
    }

    private List<String> collectForbiddenImports(List<Path> roots) throws IOException {
        try (Stream<Path> stream = roots.stream()
                .filter(Files::exists)
                .flatMap(this::walk)) {
            return stream
                    .filter(path -> path.toString().endsWith(".java"))
                    .flatMap(this::readLines)
                    .map(String::trim)
                    .filter(line -> FORBIDDEN_IMPORT_PREFIXES.stream().anyMatch(line::startsWith))
                    .toList();
        }
    }

    private Stream<Path> walk(Path path) {
        try {
            return Files.isDirectory(path) ? Files.walk(path) : Stream.of(path);
        } catch (IOException exception) {
            throw new IllegalStateException("扫描 Sample 源码失败: " + path, exception);
        }
    }

    private Stream<String> readLines(Path path) {
        try {
            return Files.readAllLines(path, StandardCharsets.UTF_8).stream();
        } catch (IOException exception) {
            throw new IllegalStateException("读取 Sample 源码失败: " + path, exception);
        }
    }
}
