package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.upload.DownloadAutoConfiguration;
import quick.start.boot.upload.DownloadOperations;
import quick.start.boot.upload.UploadAutoConfiguration;
import quick.start.boot.upload.UploadOperations;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3DownloadAutoConfigurationTest {

    @TempDir
    Path root;

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class, DownloadAutoConfiguration.class,
                    S3UploadAutoConfiguration.class, S3DownloadAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.workspace=" + root.resolve("workspace"),
                    "quick.start.boot.upload.storage=s3", "quick.start.boot.upload.s3.bucket=bucket",
                    "quick.start.boot.upload.s3.region=us-east-1",
                    "quick.start.boot.upload.s3.endpoint=http://127.0.0.1:1",
                    "quick.start.boot.upload.s3.access-key=access", "quick.start.boot.upload.s3.secret-key=secret");
    }

    @Test
    void standaloneDownloadCreatesOnlyS3DownloadInfrastructure() {
        runner().run(context -> assertThat(context).doesNotHaveBean(S3DownloadOperations.class)
            .doesNotHaveBean(S3Client.class)
            .doesNotHaveBean(S3Presigner.class));
        runner().withPropertyValues("quick.start.boot.download.enabled=true").run(context -> {
            assertThat(context).hasNotFailed()
                .hasSingleBean(S3DownloadOperations.class)
                .hasSingleBean(S3Client.class)
                .hasSingleBean(S3Presigner.class)
                .doesNotHaveBean(UploadOperations.class)
                .hasSingleBean(DownloadOperations.class);
            assertThat(root.resolve("workspace")).doesNotExist();
        });
    }

    @Test
    void uploadDirectUploadAndDownloadShareOneClientAndPresigner() {
        runner()
            .withPropertyValues("quick.start.boot.download.enabled=true", "quick.start.boot.upload.enabled=true",
                    "quick.start.boot.upload.s3.direct.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed()
                    .hasSingleBean(S3Client.class)
                    .hasSingleBean(S3Presigner.class)
                    .hasSingleBean(UploadOperations.class)
                    .hasSingleBean(S3DirectUploadOperations.class)
                    .hasSingleBean(S3DownloadOperations.class);
            });
    }

    @Test
    void customDownloadBacksOffAndSignatureDurationIsValidated() {
        var custom = mock(S3DownloadOperations.class);
        runner().withPropertyValues("quick.start.boot.download.enabled=true")
            .withBean(S3DownloadOperations.class, () -> custom)
            .run(context -> {
                assertThat(context).hasNotFailed().hasSingleBean(S3Client.class).doesNotHaveBean(S3Presigner.class);
                assertThat(context.getBean(S3DownloadOperations.class)).isSameAs(custom);
            });
        runner()
            .withPropertyValues("quick.start.boot.download.enabled=true",
                    "quick.start.boot.download.signature-duration=8d")
            .run(context -> assertThat(context).hasFailed());
    }

}
