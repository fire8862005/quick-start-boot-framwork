package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class UploadAutoConfigurationTest {

    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @org.springframework.boot.autoconfigure.EnableAutoConfiguration
    static class ExternalApplication {

    }

    @Test
    void externalApplicationDiscoversUploadWithoutManualImport() {
        new ApplicationContextRunner().withUserConfiguration(ExternalApplication.class)
            .withPropertyValues("quick.start.boot.upload.enabled=true",
                    "quick.start.boot.upload.workspace=" + root.resolve("external"))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(UploadOperations.class);
                assertThat(context).hasSingleBean(FileStorage.class);
            });
    }

    @TempDir
    Path root;

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.workspace=" + root.resolve("workspace"));
    }

    @Test
    void disabledByDefaultAndDoesNotCreateFiles() {
        runner().run(context -> {
            assertThat(context).doesNotHaveBean(UploadOperations.class).doesNotHaveBean(FileStorage.class);
            assertThat(root.resolve("workspace")).doesNotExist();
        });
    }

    @Test
    void bindsDefaultsAndUsesOneContractForFileStorage() {
        runner().withPropertyValues("quick.start.boot.upload.enabled=true").run(context -> {
            assertThat(context).hasSingleBean(UploadOperations.class).hasSingleBean(FileStorage.class);
            UploadOperations operations = context.getBean(UploadOperations.class);
            assertThat(context.getBean(UploadOptions.class)).isEqualTo(UploadOptions.defaults());
            var task = operations.init("owner",
                    new UploadRequest("empty", 0, UploadHashes.sha256(java.io.InputStream.nullInputStream()), 8));
            StoredFile result = operations.complete("owner", task.uploadId());
            assertThat(result.location().getScheme()).isEqualTo("file");
            assertThat(Path.of(result.location())).startsWith(root.resolve("workspace/files"));
            assertThat(Files.size(Path.of(result.location()))).isZero();
            assertThat(operations.complete("owner", task.uploadId())).isEqualTo(result);
        });
    }

    @Test
    void resourceProtectionIsEnabledWithoutAdditionalConfiguration() {
        runner().withPropertyValues("quick.start.boot.upload.enabled=true").run(context -> {
            var resources = context.getBean(UploadOptions.class).resources();
            assertThat(resources).isEqualTo(new UploadResourceLimits(4, 40L * 1024 * 1024 * 1024, 2));
            var uploads = context.getBean(UploadOperations.class);
            for (int i = 0; i < 4; i++) {
                uploads.init("owner", new UploadRequest("file-" + i, 1, Integer.toString(i).repeat(64), 1));
            }
            assertThatThrownBy(() -> uploads.init("owner", new UploadRequest("file-4", 1, "4".repeat(64), 1)))
                .isInstanceOf(UploadLimitExceededException.class);
        });
    }

    @Test
    void cleanupSchedulerIsOptInAndUsesConfiguredScopes() {
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.cleanup.enabled=true",
                    "quick.start.boot.upload.cleanup.scopes=owner,other",
                    "quick.start.boot.upload.cleanup.interval=10m")
            .run(context -> {
                assertThat(context).hasSingleBean(UploadCleanupScheduler.class);
                assertThat(context.getBean(UploadCleanupProperties.class).scopes()).containsExactly("owner", "other");
            });
    }

    @Test
    void cleanupCannotBeEnabledWithoutScopes() {
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.cleanup.enabled=true")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void bindsDataSizesAndDurationAndEnforcesLimits() {
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.max-file-size=4B",
                    "quick.start.boot.upload.max-chunk-size=2B", "quick.start.boot.upload.max-chunks=2",
                    "quick.start.boot.upload.buffer-size=1B", "quick.start.boot.upload.max-file-name-length=6",
                    "quick.start.boot.upload.idle-timeout=10s")
            .run(context -> {
                assertThat(context.getBean(UploadOptions.class)).isEqualTo(
                        new UploadOptions(4, 2, 2, 1, 6, Duration.ofSeconds(10), UploadResourceLimits.defaults()));
                assertThatThrownBy(() -> context.getBean(UploadOperations.class)
                    .init("owner", new UploadRequest("file", 5, "a".repeat(64), 2)))
                    .isInstanceOf(IllegalArgumentException.class);
            });
    }

    @Test
    void invalidLimitsFailBeforeCreatingDirectories() {
        runner().withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.buffer-size=0B")
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(root.resolve("workspace")).doesNotExist();
            });
    }

    @Test
    void customStorageOverridesDefaultAndKeepsTheSameCompletionMethod() {
        FileStorage storage = new FileStorage() {
            @Override
            public FileMetadata metadata(StoredFile file) {
                return file.metadata();
            }

            @Override
            public java.io.InputStream open(StoredFile file, FileMetadata snapshot, long offset, long length) {
                throw new UnsupportedOperationException("Publication fixture");
            }

            @Override
            public Optional<StoredFile> find(String key, long size, String hash, String contentType, String fileName) {
                return Optional.empty();
            }

            @Override
            public StoredFile store(String key, Path verified, long size, String hash, String contentType,
                    String fileName) {
                return new StoredFile(URI.create("custom://files/" + key), fileName, hash,
                        new quick.start.boot.upload.FileMetadata(size, contentType, "\"tag\"", null, null));
            }
        };
        runner().withPropertyValues("quick.start.boot.upload.enabled=true")
            .withBean(FileStorage.class, () -> storage)
            .run(context -> {
                assertThat(context).hasSingleBean(FileStorage.class);
                assertThat(context.getBean(FileStorage.class)).isSameAs(storage);
                UploadOperations operations = context.getBean(UploadOperations.class);
                var task = operations.init("owner",
                        new UploadRequest("empty", 0, UploadHashes.sha256(java.io.InputStream.nullInputStream()), 8));
                assertThat(operations.complete("owner", task.uploadId()).location().getScheme()).isEqualTo("custom");
                assertThat(root.resolve("workspace/files")).doesNotExist();
            });
    }

    @Test
    void customOperationsBacksOffAllDefaultInfrastructure() {
        UploadOperations custom = (UploadOperations) Proxy.newProxyInstance(UploadOperations.class.getClassLoader(),
                new Class<?>[] { UploadOperations.class }, (proxy, method, args) -> null);
        runner().withPropertyValues("quick.start.boot.upload.enabled=true")
            .withBean(UploadOperations.class, () -> custom)
            .run(context -> {
                assertThat(context).hasSingleBean(UploadOperations.class).doesNotHaveBean(FileStorage.class);
                assertThat(context.getBean(UploadOperations.class)).isSameAs(custom);
                assertThat(root.resolve("workspace")).doesNotExist();
            });
    }

    @Test
    void selectingMissingBackendFailsInsteadOfUsingFileStorage() {
        runner().withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3")
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(root.resolve("workspace")).doesNotExist();
            });
    }

}
