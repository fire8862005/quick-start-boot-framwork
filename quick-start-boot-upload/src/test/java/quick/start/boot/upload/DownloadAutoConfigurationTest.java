package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DownloadAutoConfigurationTest {

    @TempDir
    Path root;

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class, DownloadAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.workspace=" + root.resolve("workspace"));
    }

    @Test
    void disabledByDefaultAndDownloadAloneDoesNotCreateDirectoriesOrUploadBeans() {
        runner().run(context -> assertThat(context).doesNotHaveBean(DownloadOperations.class));
        runner().withPropertyValues("quick.start.boot.download.enabled=true").run(context -> {
            assertThat(context).hasNotFailed()
                .hasSingleBean(DownloadOperations.class)
                .doesNotHaveBean(UploadOperations.class)
                .hasSingleBean(FileStorage.class);
            assertThat(root.resolve("workspace")).doesNotExist();
        });
    }

    @Test
    void externalApplicationDiscoversDownloadAndCustomBeanOverridesIt() {
        new ApplicationContextRunner().withUserConfiguration(UploadAutoConfigurationTest.ExternalApplication.class)
            .withPropertyValues("quick.start.boot.download.enabled=true",
                    "quick.start.boot.upload.workspace=" + root.resolve("workspace"))
            .run(context -> assertThat(context).hasNotFailed().hasSingleBean(DownloadOperations.class));
        var custom = mock(DownloadOperations.class);
        runner().withPropertyValues("quick.start.boot.download.enabled=true")
            .withBean(DownloadOperations.class, () -> custom)
            .run(context -> assertThat(context.getBean(DownloadOperations.class)).isSameAs(custom));
    }

    @Test
    void blankWorkspaceFailsInsteadOfReadingCurrentDirectory() {
        runner().withPropertyValues("quick.start.boot.download.enabled=true", "quick.start.boot.upload.workspace=")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void customStorageFeedsUnifiedDownloadWithoutLocalWorkspace() {
        var storage = mock(FileStorage.class);
        runner().withPropertyValues("quick.start.boot.download.enabled=true", "quick.start.boot.upload.workspace=")
            .withBean(FileStorage.class, () -> storage)
            .run(context -> {
                assertThat(context).hasNotFailed().hasSingleBean(DownloadOperations.class);
                assertThat(context.getBean(FileStorage.class)).isSameAs(storage);
            });
    }

}
