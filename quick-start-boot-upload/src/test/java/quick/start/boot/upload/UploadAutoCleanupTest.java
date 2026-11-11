package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class UploadAutoCleanupTest {

    @TempDir
    Path root;

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(
                    AutoConfigurations.of(UploadAutoConfiguration.class, UploadCleanupAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.workspace=" + root);
    }

    @Test
    void discoversPersistedUserAndSharedScopesAfterRestartWithoutLists() {
        runner().run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            for (String scope : new String[] { "user:7", "app" }) {
                uploads.init(scope, new UploadRequest("file", 1, "a".repeat(64), 1));
            }
        });
        var metadata = metadataFiles();
        assertThat(metadata).hasSize(2);
        metadata.forEach(this::expire);
        runner()
            .withPropertyValues("quick.start.boot.upload.cleanup.enabled=true",
                    "quick.start.boot.upload.cleanup.interval=50ms")
            .withBean(UploadScopePolicy.class, () -> scope -> {
                throw new IllegalArgumentException("Access revoked");
            })
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThatThrownBy(() -> context.getBean(UploadOperations.class)
                    .init("app", new UploadRequest("file", 1, "b".repeat(64), 1)))
                    .hasMessageContaining("Access revoked");
                await().atMost(Duration.ofSeconds(5))
                    .untilAsserted(() -> metadata.forEach(path -> assertThat(path).doesNotExist()));
            });
    }

    private java.util.List<Path> metadataFiles() {
        try (var files = Files.walk(root.resolve("tasks"))) {
            return files.filter(path -> path.getFileName().toString().equals("task.properties")).toList();
        }
        catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    private void expire(Path metadata) {
        try {
            Files.setLastModifiedTime(metadata,
                    FileTime.fromMillis(System.currentTimeMillis() - Duration.ofDays(2).toMillis()));
        }
        catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

}
