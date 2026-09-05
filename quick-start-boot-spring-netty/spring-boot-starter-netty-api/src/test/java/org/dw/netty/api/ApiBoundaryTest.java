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
            violatingFiles = paths.filter(path -> path.toString().endsWith(".java"))
                .filter(path -> containsForbiddenImport(path, "org.dw.netty.common")
                        || containsForbiddenImport(path, "org.dw.netty.core"))
                .toList();
        }

        assertThat(violatingFiles).isEmpty();
    }

    @Test
    void businessMessageInterfacesShouldNotExposeNettyChannels() throws IOException {
        List<Path> businessPackages = List.of(Path.of("src/main/java/org/dw/netty/api/context"),
                Path.of("src/main/java/org/dw/netty/api/inbound"), Path.of("src/main/java/org/dw/netty/api/message"),
                Path.of("src/main/java/org/dw/netty/api/outbound"),
                Path.of("src/main/java/org/dw/netty/api/processor"));
        List<Path> violatingFiles;
        try (var paths = businessPackages.stream().filter(Files::exists).flatMap(this::walk)) {
            violatingFiles = paths.filter(path -> path.toString().endsWith(".java"))
                .filter(path -> containsForbiddenImport(path, "io.netty.channel.ChannelHandlerContext")
                        || containsForbiddenImport(path, "io.netty.channel.Channel"))
                .toList();
        }

        assertThat(violatingFiles).isEmpty();
    }

    private java.util.stream.Stream<Path> walk(Path root) {
        try {
            return Files.walk(root);
        }
        catch (IOException ex) {
            throw new IllegalStateException("扫描 API 源文件失败: " + root, ex);
        }
    }

    private boolean containsForbiddenImport(Path path, String forbiddenPackage) {
        try {
            return Files.readString(path).contains(forbiddenPackage);
        }
        catch (IOException ex) {
            throw new IllegalStateException("读取 API 源文件失败: " + path, ex);
        }
    }

}
