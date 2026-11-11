package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.upload.UploadAutoConfiguration;
import quick.start.boot.upload.UploadLimitExceededException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3DirectUploadLimitsTest {

    @TempDir
    Path root;

    private final S3Client client = mock(S3Client.class);

    @BeforeEach
    void storage() {
        when(client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
            .thenReturn(CreateMultipartUploadResponse.builder().uploadId("remote").build());
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(S3Exception.builder().statusCode(404).build());
    }

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class, S3UploadAutoConfiguration.class))
            .withBean(S3Client.class, () -> client)
            .withBean(S3Presigner.class, () -> mock(S3Presigner.class))
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                    "quick.start.boot.upload.workspace=" + root, "quick.start.boot.upload.s3.bucket=bucket",
                    "quick.start.boot.upload.s3.direct.enabled=true",
                    "quick.start.boot.upload.resources.max-active-tasks-per-scope=1",
                    "quick.start.boot.upload.resources.max-staging-size=1B");
    }

    @Test
    void rejectsBeforeRemoteCreationAndRestoresCountFromTasksAfterRestart() {
        runner().run(context -> {
            var uploads = context.getBean(S3DirectUploadOperations.class);
            uploads.init("owner", request());
            assertThatThrownBy(() -> uploads.init("owner", request())).isInstanceOf(UploadLimitExceededException.class);
            verify(client, times(1)).createMultipartUpload(any(CreateMultipartUploadRequest.class));
            assertThat(uploads.init("other", request()).fileSize()).isEqualTo(10);
        });
        runner().run(context -> assertThatThrownBy(
                () -> context.getBean(S3DirectUploadOperations.class).init("owner", request()))
            .isInstanceOf(UploadLimitExceededException.class));
    }

    @Test
    void failedAbortRetainsCapacityAndSuccessfulRetryReleasesIt() {
        runner().run(context -> {
            var uploads = context.getBean(S3DirectUploadOperations.class);
            var first = uploads.init("owner", request());
            when(client.abortMultipartUpload(any(AbortMultipartUploadRequest.class)))
                .thenThrow(SdkClientException.create("storage unavailable"));
            assertThatThrownBy(() -> uploads.abort("owner", first.uploadId())).isInstanceOf(java.io.IOException.class);
            assertThatThrownBy(() -> uploads.init("owner", request())).isInstanceOf(UploadLimitExceededException.class);
            when(client.abortMultipartUpload(any(AbortMultipartUploadRequest.class)))
                .thenReturn(software.amazon.awssdk.services.s3.model.AbortMultipartUploadResponse.builder().build());
            uploads.abort("owner", first.uploadId());
            uploads.abort("owner", first.uploadId());
            assertThat(uploads.init("owner", request()).fileSize()).isEqualTo(10);
        });
    }

    @Test
    void recoveredCompletionReleasesCapacityWithoutReuploading() {
        runner().run(context -> {
            var uploads = context.getBean(S3DirectUploadOperations.class);
            var first = uploads.init("owner", request());
            when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .contentLength(10L)
                .contentType("application/octet-stream")
                .eTag("\"done\"")
                .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, first.uploadId()))
                .build());
            uploads.complete("owner", first.uploadId());
            assertThat(uploads.init("owner", request()).fileSize()).isEqualTo(10);
        });
    }

    private static S3DirectUploadOperations.Request request() {
        return new S3DirectUploadOperations.Request("file.bin", 10);
    }

    @Test
    void scopePolicyRejectsBeforeCreatingRemoteOrLocalTask() {
        runner().withPropertyValues("quick.start.boot.upload.scope.allowed=owner").run(context -> {
            var uploads = context.getBean(S3DirectUploadOperations.class);
            assertThatThrownBy(() -> uploads.init("typo", request())).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("scope.allowed");
            verify(client, never()).createMultipartUpload(any(CreateMultipartUploadRequest.class));
            try (var files = java.nio.file.Files.list(root.resolve("direct-tasks"))) {
                assertThat(files).isEmpty();
            }
            var task = uploads.init("owner", request());
            assertThatThrownBy(() -> uploads.status("typo", task.uploadId()))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> uploads.presignPart("typo", task.uploadId(), 1, "0".repeat(64)))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> uploads.complete("typo", task.uploadId()))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> uploads.abort("typo", task.uploadId()))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> uploads.cleanExpired("typo")).isInstanceOf(IllegalArgumentException.class);
        });
    }

}
