package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.upload.UploadAutoConfiguration;
import quick.start.boot.upload.UploadOperations;
import quick.start.boot.upload.FileStorage;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;

class S3UploadAutoConfigurationTest {

    @TempDir
    Path root;

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class, S3UploadAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.workspace=" + root.resolve("workspace"));
    }

    @Test
    void s3DependencyAloneDoesNotCreateClientAndFileRemainsDefault() {
        runner().withPropertyValues("quick.start.boot.upload.enabled=true").run(context -> {
            assertThat(context).hasSingleBean(UploadOperations.class)
                .hasSingleBean(FileStorage.class)
                .doesNotHaveBean(S3Client.class)
                .doesNotHaveBean(S3UploadProperties.class);
        });
    }

    @Test
    void disabledS3SelectionDoesNotBindOrCreateInfrastructure() {
        runner().withPropertyValues("quick.start.boot.upload.storage=s3").run(context -> {
            assertThat(context).doesNotHaveBean(UploadOperations.class).doesNotHaveBean(S3Client.class);
            assertThat(root.resolve("workspace")).doesNotExist();
        });
    }

    @Test
    void suppliedClientIsUsedAndPropertiesAreBound() {
        S3Client client = mock(S3Client.class);
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                    "quick.start.boot.upload.s3.bucket=bucket", "quick.start.boot.upload.s3.key-prefix=attachments",
                    "quick.start.boot.upload.s3.part-size=16MB")
            .withBean(S3Client.class, () -> client)
            .run(context -> {
                assertThat(context).hasSingleBean(UploadOperations.class)
                    .hasSingleBean(FileStorage.class)
                    .hasSingleBean(S3Client.class);
                assertThat(context.getBean(S3Client.class)).isSameAs(client);
                assertThat(context.getBean(FileStorage.class)).isInstanceOf(S3FileStorage.class);
                assertThat(context.getBean(S3UploadProperties.class).partSize().toBytes()).isEqualTo(16L * 1024 * 1024);
                assertThat(context.getBean(S3UploadProperties.class).checksumAlgorithm())
                    .isEqualTo(S3ChecksumAlgorithm.SHA256);
                assertThat(root.resolve("workspace/files")).doesNotExist();
            });
    }

    @Test
    void unknownChecksumAlgorithmFailsBindingWithoutFallback() {
        runner().withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                "quick.start.boot.upload.s3.bucket=bucket", "quick.start.boot.upload.s3.checksum-algorithm=CRC64NVME")
            .withBean(S3Client.class, () -> mock(S3Client.class))
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void missingRegionOrInvalidBucketFailsWhenCreatingClient() {
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                    "quick.start.boot.upload.s3.bucket=bucket")
            .run(context -> assertThat(context).hasFailed());
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                    "quick.start.boot.upload.s3.region=us-east-1")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void createsManagedClientFromPropertiesWithoutMakingNetworkRequests() {
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                    "quick.start.boot.upload.s3.bucket=bucket", "quick.start.boot.upload.s3.region=us-east-1",
                    "quick.start.boot.upload.s3.endpoint=http://127.0.0.1:1",
                    "quick.start.boot.upload.s3.path-style=true", "quick.start.boot.upload.s3.api-call-timeout=30s",
                    "quick.start.boot.upload.s3.api-call-attempt-timeout=10s")
            .run(context -> {
                assertThat(context).hasSingleBean(UploadOperations.class).hasSingleBean(S3Client.class);
                assertThat(context.getBean(S3UploadProperties.class).pathStyle()).isTrue();
                assertThat(context.getBean(S3UploadProperties.class).apiCallTimeout())
                    .isEqualTo(java.time.Duration.ofSeconds(30));
            });
    }

    @Test
    void rejectsInvalidClientTimeoutsAndAllowsEqualPositiveTimeouts() {
        for (var values : java.util.List.<String[]>of(
                new String[] { "api-call-timeout=0s", "api-call-attempt-timeout=1s" },
                new String[] { "api-call-timeout=-1s", "api-call-attempt-timeout=1s" },
                new String[] { "api-call-timeout=5s", "api-call-attempt-timeout=0s" },
                new String[] { "api-call-timeout=5s", "api-call-attempt-timeout=-1s" },
                new String[] { "api-call-timeout=5s", "api-call-attempt-timeout=6s" })) {
            configured()
                .withPropertyValues("quick.start.boot.upload.s3." + values[0],
                        "quick.start.boot.upload.s3." + values[1])
                .run(context -> assertThat(context).hasFailed());
        }
        configured()
            .withPropertyValues("quick.start.boot.upload.s3.api-call-timeout=5s",
                    "quick.start.boot.upload.s3.api-call-attempt-timeout=5s")
            .run(context -> assertThat(context).hasNotFailed());

        for (var timeouts : java.util.List.<java.time.Duration[]>of(
                new java.time.Duration[] { java.time.Duration.ZERO, java.time.Duration.ofSeconds(1) },
                new java.time.Duration[] { java.time.Duration.ofSeconds(-1), java.time.Duration.ofSeconds(1) },
                new java.time.Duration[] { java.time.Duration.ofSeconds(5), java.time.Duration.ZERO },
                new java.time.Duration[] { java.time.Duration.ofSeconds(5), java.time.Duration.ofSeconds(-1) },
                new java.time.Duration[] { java.time.Duration.ofSeconds(5), java.time.Duration.ofSeconds(6) })) {
            var properties = new S3UploadProperties("bucket", "uploads",
                    org.springframework.util.unit.DataSize.ofMegabytes(8), null, null, "us-east-1",
                    java.net.URI.create("http://127.0.0.1:1"), true, timeouts[0], timeouts[1], null, null, null,
                    S3ChecksumAlgorithm.SHA256);
            assertThatThrownBy(() -> S3Clients.client(properties)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("S3 timeouts must be positive and attempt timeout must not exceed call timeout");
        }
    }

    @Test
    void reportsMissingOrBlankRegionBeforeBuildingTheSdkClient() {
        for (String region : new String[] { null, "" }) {
            var properties = new S3UploadProperties("bucket", "uploads",
                    org.springframework.util.unit.DataSize.ofMegabytes(8), null, null, region, null, true,
                    java.time.Duration.ofSeconds(5), java.time.Duration.ofSeconds(1), null, null, null,
                    S3ChecksumAlgorithm.SHA256);
            assertThatThrownBy(() -> S3Clients.client(properties)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("S3 region is required unless an S3Client bean is provided");
        }
    }

    @Test
    void customStoragePreventsDefaultClientCreation() {
        FileStorage custom = mock(FileStorage.class);
        runner().withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3")
            .withBean(FileStorage.class, () -> custom)
            .run(context -> {
                assertThat(context).hasSingleBean(UploadOperations.class).doesNotHaveBean(S3Client.class);
                assertThat(context.getBean(FileStorage.class)).isSameAs(custom);
            });
    }

    @Test
    void customOperationsPreventsBackendAndClientCreation() {
        UploadOperations custom = mock(UploadOperations.class);
        runner().withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3")
            .withBean(UploadOperations.class, () -> custom)
            .run(context -> {
                assertThat(context).hasSingleBean(UploadOperations.class)
                    .doesNotHaveBean(FileStorage.class)
                    .doesNotHaveBean(S3Client.class);
                assertThat(context.getBean(UploadOperations.class)).isSameAs(custom);
                assertThat(root.resolve("workspace")).doesNotExist();
            });
    }

    @Test
    void bindsExplicitSessionCredentialsAndRedactsPropertyLogging() {
        configured()
            .withPropertyValues("quick.start.boot.upload.s3.access-key=test-access",
                    "quick.start.boot.upload.s3.secret-key=test-secret",
                    "quick.start.boot.upload.s3.session-token=test-token")
            .run(context -> {
                assertThat(context).hasNotFailed();
                var properties = context.getBean(S3UploadProperties.class);
                var credentials = properties.credentialsProvider().resolveCredentials();
                assertThat(credentials).isInstanceOf(AwsSessionCredentials.class);
                assertThat(credentials.accessKeyId()).isEqualTo("test-access");
                assertThat(((AwsSessionCredentials) credentials).sessionToken()).isEqualTo("test-token");
                assertThat(properties.toString()).doesNotContain("test-access", "test-secret", "test-token");
            });
    }

    @Test
    void missingExplicitCredentialsKeepsDefaultChainAndPartialCredentialsFail() {
        configured().run(context -> {
            assertThat(context).hasNotFailed()
                .doesNotHaveBean(S3DirectUploadOperations.class)
                .doesNotHaveBean(S3Presigner.class);
            assertThat(context.getBean(S3UploadProperties.class).credentialsProvider()).isNull();
            assertThat(context.getBean(S3Client.class).serviceClientConfiguration().credentialsProvider()).isNotNull();
        });
        configured().withPropertyValues("quick.start.boot.upload.s3.access-key=test-access")
            .run(context -> assertThat(context).hasFailed());
        configured().withPropertyValues("quick.start.boot.upload.s3.secret-key=test-secret")
            .run(context -> assertThat(context).hasFailed());
        configured().withPropertyValues("quick.start.boot.upload.s3.session-token=test-token")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void directIsOptInAndCoexistsWithServerUpload() {
        configured()
            .withPropertyValues("quick.start.boot.upload.s3.direct.enabled=true",
                    "quick.start.boot.upload.s3.access-key=test-access",
                    "quick.start.boot.upload.s3.secret-key=test-secret")
            .run(context -> {
                assertThat(context).hasNotFailed()
                    .hasSingleBean(UploadOperations.class)
                    .hasSingleBean(S3DirectUploadOperations.class)
                    .hasSingleBean(S3Presigner.class);
                assertThat(root.resolve("workspace/direct-tasks")).isDirectory();
            });
        configured()
            .withPropertyValues("quick.start.boot.upload.s3.direct.enabled=true",
                    "quick.start.boot.upload.s3.direct.signature-duration=8d")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void disabledUploadAndFileSelectionDoNotCreateDirectInfrastructure() {
        runner().withPropertyValues("quick.start.boot.upload.s3.direct.enabled=true")
            .run(context -> assertThat(context).doesNotHaveBean(S3Presigner.class)
                .doesNotHaveBean(S3DirectUploadOperations.class));
        runner()
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=file",
                    "quick.start.boot.upload.s3.direct.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(UploadOperations.class)
                .doesNotHaveBean(S3Presigner.class)
                .doesNotHaveBean(S3DirectUploadOperations.class));
    }

    private ApplicationContextRunner configured() {
        return runner().withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                "quick.start.boot.upload.s3.bucket=bucket", "quick.start.boot.upload.s3.region=us-east-1",
                "quick.start.boot.upload.s3.endpoint=http://127.0.0.1:1", "quick.start.boot.upload.s3.path-style=true");
    }

}
