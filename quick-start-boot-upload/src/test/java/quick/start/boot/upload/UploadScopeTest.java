package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class UploadScopeTest {

    @TempDir
    Path root;

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.workspace=" + root);
    }

    @Test
    void configuredScopesRejectTyposAcrossEveryOperationBeforeCreatingTasks() {
        runner().withPropertyValues("quick.start.boot.upload.scope.allowed=tenant:1/user:2").run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            var request = new UploadRequest("file", 1, "a".repeat(64), 1);
            assertThatThrownBy(() -> uploads.init("tenant:typo", request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("scope");
            try (var paths = Files.list(root.resolve("tasks"))) {
                assertThat(paths).isEmpty();
            }
            var task = uploads.init("tenant:1/user:2", request);
            String wrong = "tenant:typo";
            assertThatThrownBy(() -> uploads.status(wrong, task.uploadId()))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(
                    () -> uploads.uploadChunk(wrong, task.uploadId(), 1, java.io.InputStream.nullInputStream(), null))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> uploads.complete(wrong, task.uploadId()))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> uploads.cleanExpired(wrong)).isInstanceOf(IllegalArgumentException.class);
        });
    }

    @Test
    void malformedScopesAreRejectedRatherThanSilentlyTrimmed() {
        runner().run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            for (String scope : List.of(" tenant", "tenant ", "../tenant", "tenant\nother", "租户", "a".repeat(129))) {
                assertThatThrownBy(() -> uploads.init(scope, new UploadRequest("file", 1, "a".repeat(64), 1)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("scope");
            }
        });
    }

    @Test
    void cleanupScopeTyposFailAtStartup() {
        runner().withPropertyValues("quick.start.boot.upload.scope.allowed=tenant:1",
                "quick.start.boot.upload.cleanup.enabled=true", "quick.start.boot.upload.cleanup.scopes=tenant:typo")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void businessPolicyChecksDynamicScopesAndPropagatesDirectoryFailures() {
        java.util.Set<String> tenants = new java.util.HashSet<>(List.of("tenant:1"));
        runner().withBean(UploadScopePolicy.class, () -> scope -> {
            if (!tenants.contains(scope)) {
                throw new IllegalArgumentException("Unknown upload scope");
            }
        }).run(context -> {
            var uploads = context.getBean(UploadOperations.class);
            var request = new UploadRequest("file", 1, "a".repeat(64), 1);
            assertThatThrownBy(() -> uploads.init("tenant:2", request)).hasMessageContaining("Unknown upload scope");
            tenants.add("tenant:2");
            var task = uploads.init("tenant:2", request);
            tenants.remove("tenant:2");
            assertThatThrownBy(() -> uploads.status("tenant:2", task.uploadId()))
                .hasMessageContaining("Unknown upload scope");
        });
    }

    @Test
    void allowListConfigurationRejectsMalformedScopes() {
        for (String scope : List.of("tenant space", "tenant\n2", "a".repeat(129))) {
            runner().withPropertyValues("quick.start.boot.upload.scope.allowed[0]=" + scope)
                .run(context -> assertThat(context).hasFailed());
        }
    }

}
