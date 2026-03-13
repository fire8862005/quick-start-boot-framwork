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
 * 约束 Sample 主源码不得再直接依赖 `org.dw.netty.common.*` 或 `org.dw.netty.core.*`。
 */
class SamplePublicSpiDependencyTest {

    @Test
    void shouldOnlyDependOnPublicApiPackagesInSampleMainSources() throws IOException {
        Path sampleMainJava = Path.of("src", "main", "java");
        try (Stream<Path> stream = Files.walk(sampleMainJava)) {
            List<String> forbiddenImports = stream
                    .filter(path -> path.toString().endsWith(".java"))
                    .flatMap(this::readLines)
                    .map(String::trim)
                    .filter(line -> line.startsWith("import org.dw.netty.common.")
                            || line.startsWith("import org.dw.netty.core."))
                    .toList();

            assertThat(forbiddenImports).isEmpty();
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