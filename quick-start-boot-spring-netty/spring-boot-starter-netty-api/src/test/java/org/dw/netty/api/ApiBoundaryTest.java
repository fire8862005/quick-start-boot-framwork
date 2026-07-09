package org.dw.netty.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

class ApiBoundaryTest {

    @Test
    void apiSourcesShouldNotDependOnCommonOrCorePackages() throws IOException {
        Path sourceRoot = Path.of("src/main/java");
        List<Path> violatingFiles;
        try (var paths = Files.walk(sourceRoot)) {
            violatingFiles = paths
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> containsForbiddenImport(path, "org.dw.netty.common")
                            || containsForbiddenImport(path, "org.dw.netty.core"))
                    .toList();
        }

        assertThat(violatingFiles).isEmpty();
    }

    private boolean containsForbiddenImport(Path path, String forbiddenPackage) {
        try {
            return Files.readString(path).contains(forbiddenPackage);
        } catch (IOException ex) {
            throw new IllegalStateException("读取 API 源文件失败: " + path, ex);
        }
    }
}
