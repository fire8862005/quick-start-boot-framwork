package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.util.unit.DataSize;
import quick.start.boot.upload.UploadProperties;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListPartsRequest;
import software.amazon.awssdk.services.s3.model.ListPartsResponse;
import software.amazon.awssdk.services.s3.model.Part;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3DirectUploadOperationsTest {

    @TempDir
    Path root;

    private S3Client client;

    private static final Instant NOW = Instant.parse("2026-10-10T00:00:00Z");

    private static final String CHECKSUM_HEADER = "x-amz-checksum-sha256";

    private static final String TASK_METADATA_FILE = "task.properties";

    private static final String MANIFEST_CHECKSUM_PREFIX = "checksum.";

    private static final String MANIFEST_COMPLETION_PREPARED = "completionPrepared";

    private static final byte[] CHECKSUM_BYTES = new byte[S3UploadProtocol.SHA256_BYTES];

    private static final String CHECKSUM = Base64.getEncoder().encodeToString(CHECKSUM_BYTES);

    private static final String CHECKSUM_HEX = HexFormat.of().formatHex(CHECKSUM_BYTES);

    private static final String OTHER_CHECKSUM_HEX = "ab".repeat(S3UploadProtocol.SHA256_BYTES);

    @Test
    void storesFileContentTypeAtMultipartCreationAndPreservesItAfterRestart() throws Exception {
        var task = operations().init("tenant",
                new S3DirectUploadOperations.Request("document.pdf", 10, "application/pdf"));
        var creation = ArgumentCaptor.forClass(CreateMultipartUploadRequest.class);
        verify(client).createMultipartUpload(creation.capture());
        assertThat(creation.getValue().contentType()).isEqualTo("application/pdf");
        assertThat(loadMetadata(task.uploadId()).getProperty("contentType")).isEqualTo("application/pdf");
        authorize("tenant", task.uploadId(), S3UploadProtocol.FIRST_PART_NUMBER, CHECKSUM_HEX);
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(ListPartsResponse.builder().build());
        assertThat(operations().status("tenant", task.uploadId()).contentType()).isEqualTo("application/pdf");
        assertThat(loadMetadata(task.uploadId()).getProperty("contentType")).isEqualTo("application/pdf");
        assertThat(new S3DirectUploadOperations.Request("file", 10).contentType())
            .isEqualTo(quick.start.boot.upload.UploadContentTypes.DEFAULT);
        assertThatThrownBy(() -> new S3DirectUploadOperations.Request("file", 10, "image/*"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingTaskOperationsDoNotCreateDirectoriesOrLocks() throws Exception {
        var ops = operations();
        String missingId = java.util.UUID.randomUUID().toString().replace("-", "");
        assertThatThrownBy(() -> ops.status("tenant", missingId)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.presignPart("tenant", missingId, S3UploadProtocol.FIRST_PART_NUMBER, CHECKSUM_HEX))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.complete("tenant", missingId)).isInstanceOf(IllegalArgumentException.class);
        ops.abort("tenant", missingId);
        assertThat(ops.cleanExpired("tenant")).isZero();
        try (var paths = java.nio.file.Files.list(root)) {
            assertThat(paths).isEmpty();
        }
        verifyNoInteractions(client);

        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        assertThatThrownBy(() -> ops.status("other-tenant", task.uploadId()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(root.resolve(DirectUploadRepository.scopeKey("other-tenant"))).doesNotExist();
    }

    @Test
    void completedQueriesAndRetriesDoNotRewriteMetadata() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .eTag("\"tag\"")
            .contentType("application/octet-stream")
            .contentLength(task.fileSize())
            .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, task.uploadId()))
            .build());
        var result = ops.complete("tenant", task.uploadId());
        assertThat(loadMetadata(task.uploadId()).getProperty("completed")).isEqualTo(Boolean.TRUE.toString());
        Path metadata = metadataPath(task.uploadId());
        byte[] original = java.nio.file.Files.readAllBytes(metadata);
        var sentinel = java.nio.file.attribute.FileTime.from(NOW.minus(Duration.ofHours(1)));
        java.nio.file.Files.setLastModifiedTime(metadata, sentinel);
        var actualModified = java.nio.file.Files.getLastModifiedTime(metadata);
        var later = operations(Clock.fixed(NOW.plus(Duration.ofHours(1)), ZoneOffset.UTC), mock(S3Presigner.class));
        assertThat(later.status("tenant", task.uploadId()).completedFile()).isEqualTo(result);
        assertThat(later.complete("tenant", task.uploadId())).isEqualTo(result);
        assertThat(result.fileName()).isEqualTo("file.bin");
        assertThat(result.metadata().eTag()).isEqualTo("\"tag\"");
        assertThatThrownBy(() -> later.abort("tenant", task.uploadId())).isInstanceOf(IllegalStateException.class);
        assertThat(java.nio.file.Files.readAllBytes(metadata)).isEqualTo(original);
        assertThat(java.nio.file.Files.getLastModifiedTime(metadata)).isEqualTo(actualModified);
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    @Test
    void completedRecordRejectsReplacementAfterRestart() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("合同.pdf", 10, "application/pdf"));
        var original = HeadObjectResponse.builder()
            .contentLength(10L)
            .contentType("application/pdf")
            .eTag("\"original\"")
            .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, task.uploadId()))
            .build();
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(original);
        var file = ops.complete("tenant", task.uploadId());
        assertThat(file.fileName()).isEqualTo("合同.pdf");
        assertThat(operations().complete("tenant", task.uploadId())).isEqualTo(file);
        when(client.headObject(any(HeadObjectRequest.class)))
            .thenReturn(original.toBuilder().eTag("\"replacement\"").build());
        assertThatThrownBy(() -> operations().complete("tenant", task.uploadId())).isInstanceOf(IOException.class)
            .hasMessageContaining("changed");
    }

    @BeforeEach
    void prepare() {
        client = mock(S3Client.class);
        when(client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
            .thenReturn(CreateMultipartUploadResponse.builder().uploadId("remote-id").build());
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(missing());
    }

    private DefaultS3DirectUploadOperations operations(Clock clock, S3Presigner signer) throws IOException {
        return operations(clock, signer, quick.start.boot.upload.UploadScopePolicy::requireValid);
    }

    private DefaultS3DirectUploadOperations operations(Clock clock, S3Presigner signer,
            quick.start.boot.upload.UploadScopePolicy policy) throws IOException {
        var uploads = new UploadProperties(true, "s3", root.toString(), DataSize.ofGigabytes(20),
                DataSize.ofMegabytes(8), 100000, DataSize.ofKilobytes(64), 255, Duration.ofHours(24),
                UploadProperties.Resources.defaults());
        return new DefaultS3DirectUploadOperations(client, signer, new DirectUploadRepository(root, policy),
                S3UploadOptions.defaults("bucket"), uploads, new S3DirectUploadProperties(true, Duration.ofMinutes(15)),
                clock);
    }

    private DefaultS3DirectUploadOperations operations() throws IOException {
        return operations(Clock.fixed(NOW, ZoneOffset.UTC), mock(S3Presigner.class));
    }

    @Test
    void discoversExpiredTasksAcrossScopesAfterAccessRevokedAndPreservesActiveAndCompleted() throws Exception {
        var ops = operations();
        var first = ops.init("user:7", new S3DirectUploadOperations.Request("first", 10));
        var second = ops.init("app", new S3DirectUploadOperations.Request("second", 10));
        var done = ops.init("app", new S3DirectUploadOperations.Request("done", 10));
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .eTag("\"done\"")
            .contentType("application/octet-stream")
            .contentLength(10L)
            .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, done.uploadId()))
            .build());
        ops.complete("app", done.uploadId());
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(missing());
        Clock laterClock = Clock.fixed(NOW.plus(Duration.ofDays(2)), ZoneOffset.UTC);
        var active = operations(laterClock, mock(S3Presigner.class)).init("app",
                new S3DirectUploadOperations.Request("active", 10));
        var background = operations(laterClock, mock(S3Presigner.class), scope -> {
            throw new IllegalArgumentException("Access revoked");
        });
        assertThatThrownBy(() -> background.status("app", active.uploadId())).hasMessage("Access revoked");
        assertThat(background.cleanExpired()).isEqualTo(2);
        assertThat(background.cleanExpired()).isZero();
        var requests = ArgumentCaptor.forClass(AbortMultipartUploadRequest.class);
        verify(client, org.mockito.Mockito.times(2)).abortMultipartUpload(requests.capture());
        assertThat(requests.getAllValues().stream().map(AbortMultipartUploadRequest::key))
            .anyMatch(key -> key.endsWith(first.uploadId()))
            .anyMatch(key -> key.endsWith(second.uploadId()));
        for (var task : java.util.List.of(active, done)) {
            assertThat(root.resolve(DirectUploadRepository.scopeKey("app"))
                .resolve(task.uploadId())
                .resolve(TASK_METADATA_FILE)).exists();
        }
        for (String scope : java.util.List.of("user:7", "app")) {
            var task = scope.equals("app") ? second : first;
            try (var files = java.nio.file.Files
                .list(root.resolve(DirectUploadRepository.scopeKey(scope)).resolve(task.uploadId()))) {
                assertThat(files.map(path -> path.getFileName().toString())).containsExactly("task.lock");
            }
        }
    }

    @Test
    void expandsPartSizeOnlyWhenNeededAndKeepsExactDivisionWithinTenThousandParts() throws Exception {
        var options = new S3UploadOptions("bucket", "uploads", S3UploadOptions.MIN_PART_SIZE, null, null);
        var uploads = new UploadProperties(true, "s3", root.toString(),
                DataSize.ofBytes(S3UploadProtocol.MAX_OBJECT_SIZE), DataSize.ofMegabytes(8), 100000,
                DataSize.ofKilobytes(64), 255, Duration.ofHours(24), UploadProperties.Resources.defaults());
        var ops = new DefaultS3DirectUploadOperations(client, mock(S3Presigner.class), new DirectUploadRepository(root),
                options, uploads, new S3DirectUploadProperties(true, Duration.ofMinutes(15)),
                Clock.fixed(NOW, ZoneOffset.UTC));
        long exact = (S3UploadOptions.MIN_PART_SIZE + 1) * S3UploadProtocol.MAX_PARTS;
        for (long size : new long[] { exact - 1, exact, exact + 1 }) {
            var task = ops.init("tenant", new S3DirectUploadOperations.Request("large.bin", size));
            long expected = (size + S3UploadProtocol.MAX_PARTS - 1) / S3UploadProtocol.MAX_PARTS;
            assertThat(task.partSize()).isEqualTo(expected);
            assertThat(task.totalParts()).isLessThanOrEqualTo(S3UploadProtocol.MAX_PARTS);
        }
    }

    @Test
    void acceptsExactly1024ObjectKeyBytesAndRejectsLongerKeysBeforeRemoteCreation() throws Exception {
        var uploads = new UploadProperties(true, "s3", root.toString(), DataSize.ofGigabytes(20),
                DataSize.ofMegabytes(8), 100000, DataSize.ofKilobytes(64), 255, Duration.ofHours(24),
                UploadProperties.Resources.defaults());
        for (int prefixLength : new int[] { 919, 920 }) {
            var options = new S3UploadOptions("bucket", "p".repeat(prefixLength), S3UploadOptions.MIN_PART_SIZE, null,
                    null);
            var ops = new DefaultS3DirectUploadOperations(client, mock(S3Presigner.class),
                    new DirectUploadRepository(root), options, uploads,
                    new S3DirectUploadProperties(true, Duration.ofMinutes(15)), Clock.fixed(NOW, ZoneOffset.UTC));
            if (prefixLength == 919) {
                assertThat(ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 1)).totalParts())
                    .isOne();
                var creation = ArgumentCaptor.forClass(CreateMultipartUploadRequest.class);
                verify(client).createMultipartUpload(creation.capture());
                assertThat(creation.getValue().key().getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSize(1024);
            }
            else {
                clearInvocations(client);
                assertThatThrownBy(() -> ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 1)))
                    .isInstanceOf(IllegalArgumentException.class);
                verifyNoInteractions(client);
            }
        }
    }

    @Test
    void rejectsMissingRemoteUploadIdAndInvalidRequestBeforeSavingTask() throws Exception {
        var ops = operations();
        assertThatThrownBy(() -> ops.init("tenant", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.init("tenant", new S3DirectUploadOperations.Request("a".repeat(256), 1)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 0)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", -1)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.init("tenant",
                new S3DirectUploadOperations.Request("file.bin", DataSize.ofGigabytes(20).toBytes() + 1)))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(client);
        for (String remoteId : new String[] { null, " " }) {
            when(client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
                .thenReturn(CreateMultipartUploadResponse.builder().uploadId(remoteId).build());
            assertThatThrownBy(() -> ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 1)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("multipart upload ID");
        }
        try (var paths = java.nio.file.Files.walk(root)) {
            assertThat(paths.filter(path -> path.getFileName().toString().equals(TASK_METADATA_FILE))).isEmpty();
        }
    }

    @Test
    void acceptsExactConfiguredAndProtocolFileLimits() throws Exception {
        var uploads = new UploadProperties(true, "s3", root.toString(),
                DataSize.ofBytes(S3UploadProtocol.MAX_OBJECT_SIZE + 1), DataSize.ofMegabytes(8), 100000,
                DataSize.ofKilobytes(64), 255, Duration.ofHours(24), UploadProperties.Resources.defaults());
        var ops = new DefaultS3DirectUploadOperations(client, mock(S3Presigner.class), new DirectUploadRepository(root),
                S3UploadOptions.defaults("bucket"), uploads, new S3DirectUploadProperties(true, Duration.ofMinutes(15)),
                Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(ops
            .init("tenant", new S3DirectUploadOperations.Request("a".repeat(255), S3UploadProtocol.MAX_OBJECT_SIZE))
            .fileSize()).isEqualTo(S3UploadProtocol.MAX_OBJECT_SIZE);
        assertThatThrownBy(() -> ops.init("tenant",
                new S3DirectUploadOperations.Request("file.bin", S3UploadProtocol.MAX_OBJECT_SIZE + 1)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(operations()
            .init("tenant", new S3DirectUploadOperations.Request("file.bin", DataSize.ofGigabytes(20).toBytes()))
            .fileSize()).isEqualTo(DataSize.ofGigabytes(20).toBytes());
    }

    @Test
    void persistsSessionAndRecoversAfterCompletionResponseIsLost() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("large.bin", 10));
        authorize("tenant", task.uploadId(), S3UploadProtocol.FIRST_PART_NUMBER, CHECKSUM_HEX);
        var create = ArgumentCaptor.forClass(CreateMultipartUploadRequest.class);
        verify(client).createMultipartUpload(create.capture());
        assertThat(create.getValue().key()).startsWith("uploads/direct/");
        assertThat(create.getValue().metadata()).containsEntry("direct-upload-id", task.uploadId())
            .doesNotContainKey("sha256");
        when(client.listParts(any(ListPartsRequest.class)))
            .thenReturn(ListPartsResponse.builder().parts(part(1, 10)).isTruncated(false).build());
        assertThat(operations().status("tenant", task.uploadId()).uploadedParts()).hasSize(1);

        AtomicBoolean published = new AtomicBoolean();
        when(client.headObject(any(HeadObjectRequest.class))).thenAnswer(invocation -> {
            if (!published.get()) {
                throw missing();
            }
            return HeadObjectResponse.builder()
                .eTag("\"tag\"")
                .contentType("application/octet-stream")
                .contentLength(10L)
                .metadata(Map.of("direct-upload-id", task.uploadId()))
                .build();
        });
        when(client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class))).thenAnswer(invocation -> {
            published.set(true);
            throw SdkClientException.create("response lost");
        });
        assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IOException.class);
        var result = operations().complete("tenant", task.uploadId());
        assertThat(result.fileSize()).isEqualTo(10);
        assertThat(result.location().toString()).startsWith("s3://bucket/uploads/direct/");
        assertThat(ops.complete("tenant", task.uploadId())).isEqualTo(result);
        assertThat(ops.status("tenant", task.uploadId()).completedFile()).isEqualTo(result);
        verify(client, times(1)).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
        assertThatThrownBy(() -> ops.abort("tenant", task.uploadId())).isInstanceOf(IllegalStateException.class);
        verify(client, never()).abortMultipartUpload(any(AbortMultipartUploadRequest.class));
    }

    @Test
    void refusesForeignScopeInvalidPartsMissingChecksumsAndPermissionErrors() throws Exception {
        var ops = operations();
        var task = ops.init("tenant-a", new S3DirectUploadOperations.Request("file.bin", 10));
        assertThatThrownBy(() -> ops.status("tenant-b", task.uploadId())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.presignPart("tenant-a", task.uploadId(), 0, "0".repeat(64)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ops.presignPart("tenant-a", task.uploadId(), 1, "bad"))
            .isInstanceOf(IllegalArgumentException.class);
        when(client.listParts(any(ListPartsRequest.class)))
            .thenReturn(ListPartsResponse.builder().parts(part(1, 9)).build());
        assertThatThrownBy(() -> ops.complete("tenant-a", task.uploadId())).isInstanceOf(IOException.class);
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(
                ListPartsResponse.builder().parts(Part.builder().partNumber(1).size(10L).eTag("etag").build()).build());
        assertThatThrownBy(() -> ops.complete("tenant-a", task.uploadId())).isInstanceOf(IOException.class);
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(S3Exception.builder().statusCode(403).build());
        assertThatThrownBy(() -> ops.complete("tenant-a", task.uploadId())).isInstanceOf(IOException.class);
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    @Test
    void readsAllPagesAndCompletesUsingServerObservedParts() throws Exception {
        var ops = operations();
        long partSize = 8L * 1024 * 1024;
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", partSize + 10));
        for (int number = S3UploadProtocol.FIRST_PART_NUMBER; number <= task.totalParts(); number++) {
            authorize("tenant", task.uploadId(), number, CHECKSUM_HEX);
        }
        when(client.listParts(any(ListPartsRequest.class))).thenAnswer(invocation -> {
            var request = invocation.getArgument(0, ListPartsRequest.class);
            return request.partNumberMarker() == null ? ListPartsResponse.builder()
                .parts(part(1, partSize))
                .isTruncated(true)
                .nextPartNumberMarker(1)
                .build() : ListPartsResponse.builder().parts(part(2, 10)).isTruncated(false).build();
        });
        when(client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class))).thenAnswer(invocation -> {
            when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .eTag("\"tag\"")
                .contentType("application/octet-stream")
                .contentLength(partSize + 10)
                .metadata(Map.of("direct-upload-id", task.uploadId()))
                .build());
            return CompleteMultipartUploadResponse.builder().build();
        });
        assertThat(ops.complete("tenant", task.uploadId()).fileSize()).isEqualTo(partSize + 10);
        var completion = ArgumentCaptor.forClass(CompleteMultipartUploadRequest.class);
        verify(client).completeMultipartUpload(completion.capture());
        assertThat(completion.getValue().multipartUpload().parts()).hasSize(2)
            .allSatisfy(p -> assertThat(p.checksumSHA256()).isEqualTo(CHECKSUM));
    }

    @Test
    void signsPartSizeChecksumAndUsesRealSdkPresigner() throws Exception {
        try (var signer = S3Presigner.builder()
            .region(Region.US_EAST_1)
            .endpointOverride(java.net.URI.create("http://localhost:9000"))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "secret")))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build()) {
            var ops = operations(Clock.systemUTC(), signer);
            var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
            var url = ops.presignPart("tenant", task.uploadId(), 1, "0".repeat(64));
            assertThat(url.url().getHost()).isEqualTo("localhost");
            assertThat(url.url().getPath()).startsWith("/bucket/uploads/direct/");
            assertThat(url.url().getQuery()).contains("X-Amz-Signature=", "uploadId=remote-id", "partNumber=1");
            assertThat(url.headers()).containsEntry("x-amz-checksum-sha256", List.of(CHECKSUM));
            assertThat(url.size()).isEqualTo(10);
            assertThat(url.expiresAt()).isAfter(Instant.now());
        }
    }

    @Test
    void cleansExpiredTasksAndRetainsTaskWhenAbortFails() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        var expired = operations(Clock.fixed(NOW.plus(Duration.ofDays(2)), ZoneOffset.UTC), mock(S3Presigner.class));
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(ListPartsResponse.builder().build());
        assertThat(expired.status("tenant", task.uploadId()).uploadId()).isEqualTo(task.uploadId());
        assertThatThrownBy(() -> expired.presignPart("tenant", task.uploadId(), 1, "0".repeat(64)))
            .isInstanceOf(IllegalStateException.class);
        when(client.abortMultipartUpload(any(AbortMultipartUploadRequest.class)))
            .thenThrow(SdkClientException.create("network"));
        assertThatThrownBy(() -> expired.cleanExpired("tenant")).isInstanceOf(IOException.class);
        when(client.abortMultipartUpload(any(AbortMultipartUploadRequest.class))).thenThrow(S3Exception.builder()
            .statusCode(404)
            .awsErrorDetails(AwsErrorDetails.builder().errorCode("NoSuchUpload").build())
            .build());
        assertThat(expired.cleanExpired("tenant")).isEqualTo(1);
        assertThat(expired.cleanExpired("tenant")).isZero();
        assertThatThrownBy(() -> ops.status("tenant", task.uploadId())).isInstanceOf(IllegalArgumentException.class);
        ops.abort("tenant", task.uploadId());
    }

    @Test
    void cleanupKeepsActiveTasksAndExpiresAtTheExactIdleDeadline() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        assertThat(ops.cleanExpired("tenant")).isZero();
        verify(client, never()).abortMultipartUpload(any(AbortMultipartUploadRequest.class));
        var later = operations(Clock.fixed(NOW.plus(Duration.ofHours(24)), ZoneOffset.UTC), mock(S3Presigner.class));
        assertThat(later.cleanExpired("tenant")).isOne();
        assertThat(later.cleanExpired("tenant")).isZero();
        assertThatThrownBy(() -> later.status("tenant", task.uploadId())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void expiryRetainsRecordWhenLocalTempDeletionFailsAndRetriesAfterRemoteAbort() throws Exception {
        var task = operations().init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        Path directory = metadataPath(task.uploadId()).getParent();
        Path temp = directory.resolve("task.tmp");
        java.nio.file.Files.createDirectory(temp);
        java.nio.file.Files.writeString(temp.resolve("blocked"), "blocked");
        var later = operations(Clock.fixed(NOW.plus(Duration.ofDays(2)), ZoneOffset.UTC), mock(S3Presigner.class));
        assertThatThrownBy(() -> later.cleanExpired("tenant")).isInstanceOf(IOException.class);
        assertThat(metadataPath(task.uploadId())).exists();
        java.nio.file.Files.delete(temp.resolve("blocked"));
        assertThat(later.cleanExpired("tenant")).isOne();
        try (var files = java.nio.file.Files.list(directory)) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactly("task.lock");
        }
    }

    @Test
    void rejectsChangingOnlyTheBucketOrOnlyThePrefixBeforeNetworkAccess() throws Exception {
        var task = operations().init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        var uploads = new UploadProperties(true, "s3", root.toString(), DataSize.ofGigabytes(20),
                DataSize.ofMegabytes(8), 100000, DataSize.ofKilobytes(64), 255, Duration.ofHours(24),
                UploadProperties.Resources.defaults());
        for (var options : List.of(new S3UploadOptions("other", "uploads", S3UploadOptions.MIN_PART_SIZE, null, null),
                new S3UploadOptions("bucket", "other", S3UploadOptions.MIN_PART_SIZE, null, null))) {
            var changed = new DefaultS3DirectUploadOperations(client, mock(S3Presigner.class),
                    new DirectUploadRepository(root), options, uploads,
                    new S3DirectUploadProperties(true, Duration.ofMinutes(15)), Clock.fixed(NOW, ZoneOffset.UTC));
            clearInvocations(client);
            assertThatThrownBy(() -> changed.status("tenant", task.uploadId())).isInstanceOf(IOException.class)
                .hasMessageContaining("configuration changed");
            verifyNoInteractions(client);
        }
    }

    @Test
    void failsClosedOnIncompletePartsPaginationAndWrongCompletedObject() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(ListPartsResponse.builder().build());
        assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IllegalStateException.class);
        when(client.listParts(any(ListPartsRequest.class)))
            .thenReturn(ListPartsResponse.builder().isTruncated(true).nextPartNumberMarker(0).build());
        assertThatThrownBy(() -> ops.status("tenant", task.uploadId())).isInstanceOf(IOException.class);
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .eTag("\"tag\"")
            .contentType("application/octet-stream")
            .contentLength(10L)
            .metadata(Map.of("direct-upload-id", "other-id"))
            .build());
        assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IOException.class);
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    @Test
    void pinsCompletedVersionAndPreservesItAfterRestart() throws Exception {
        for (String version : List.of("v1", "null")) {
            var ops = operations();
            var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
            when(client.headObject(any(HeadObjectRequest.class))).thenThrow(missing());
            when(client.listParts(any(ListPartsRequest.class)))
                .thenReturn(ListPartsResponse.builder().parts(part(1, 10)).build());
            var head = HeadObjectResponse.builder()
                .eTag("\"tag\"")
                .contentType(task.contentType())
                .contentLength(10L)
                .versionId(version)
                .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, task.uploadId()))
                .build();
            when(client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class))).thenAnswer(invocation -> {
                when(client.headObject(any(HeadObjectRequest.class))).thenReturn(head);
                return CompleteMultipartUploadResponse.builder().versionId(version).build();
            });
            String expectedVersion = "null".equals(version) ? null : version;
            assertThat(ops.complete("tenant", task.uploadId()).versionId()).isEqualTo(expectedVersion);
            clearInvocations(client);
            assertThat(operations().complete("tenant", task.uploadId()).versionId()).isEqualTo(expectedVersion);
            assertThat(operations().status("tenant", task.uploadId()).completedFile().versionId())
                .isEqualTo(expectedVersion);
            var request = ArgumentCaptor.forClass(HeadObjectRequest.class);
            verify(client, times(2)).headObject(request.capture());
            assertThat(request.getAllValues())
                .allSatisfy(value -> assertThat(value.versionId()).isEqualTo("null".equals(version) ? null : version));
            when(client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(head.toBuilder().versionId("other").build());
            assertThatThrownBy(() -> operations().complete("tenant", task.uploadId())).isInstanceOf(IOException.class);
        }
    }

    @Test
    void rejectsTheWrongVersionReturnedImmediatelyAfterRemoteCompletion() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        when(client.listParts(any(ListPartsRequest.class)))
            .thenReturn(ListPartsResponse.builder().parts(part(1, 10)).build());
        when(client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class))).thenAnswer(invocation -> {
            when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .eTag("\"tag\"")
                .contentType(task.contentType())
                .contentLength(10L)
                .versionId("v2")
                .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, task.uploadId()))
                .build());
            return CompleteMultipartUploadResponse.builder().versionId("v1").build();
        });
        assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IOException.class)
            .hasMessageContaining("identity mismatch");
        assertThat(loadMetadata(task.uploadId()).getProperty("completed")).isNotEqualTo("true");
    }

    @Test
    void rejectsMissingOrIncorrectCompletedObjectSizes() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        for (Long size : new Long[] { null, 9L, 11L }) {
            when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .eTag("\"tag\"")
                .contentType(task.contentType())
                .contentLength(size)
                .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, task.uploadId()))
                .build());
            assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IOException.class)
                .hasMessageContaining("identity mismatch");
        }
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    @Test
    void rejectsPartMetadataWithEitherMissingNumberOrMissingSize() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        for (var part : List.of(part(1, 10).toBuilder().partNumber((Integer) null).build(),
                part(1, 10).toBuilder().size((Long) null).build())) {
            when(client.listParts(any(ListPartsRequest.class)))
                .thenReturn(ListPartsResponse.builder().parts(part).build());
            assertThatThrownBy(() -> ops.status("tenant", task.uploadId())).isInstanceOf(IOException.class)
                .hasMessage("Invalid S3 direct part metadata");
        }
    }

    @Test
    void acceptsTheLastPartMarkerAndRejectsMissingOrOutOfBoundsMarkers() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(
                ListPartsResponse.builder().isTruncated(true).nextPartNumberMarker(S3UploadProtocol.MAX_PARTS).build(),
                ListPartsResponse.builder().isTruncated(false).build());
        assertThat(ops.status("tenant", task.uploadId()).uploadedParts()).isEmpty();
        for (Integer marker : new Integer[] { null, S3UploadProtocol.MAX_PARTS + 1, 0 }) {
            when(client.listParts(any(ListPartsRequest.class)))
                .thenReturn(ListPartsResponse.builder().isTruncated(true).nextPartNumberMarker(marker).build());
            assertThatThrownBy(() -> ops.status("tenant", task.uploadId())).isInstanceOf(IOException.class);
        }
    }

    @Test
    void rejectsInvalidScopeAndTaskIdsWithoutRemoteRequests() throws Exception {
        var ops = operations();
        for (String value : new String[] { null, "", " " }) {
            assertThatThrownBy(() -> ops.init(value, new S3DirectUploadOperations.Request("file.bin", 1)))
                .isInstanceOf(IllegalArgumentException.class);
        }
        for (String id : new String[] { null, "invalid-id" }) {
            assertThatThrownBy(() -> ops.status("tenant", id)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 1)).fileSize()).isOne();
    }

    @Test
    void validatesDirectSignatureDurationAgainstProtocolAndTaskExpiryLimits() {
        var maximum = Duration.ofDays(7);
        assertThatThrownBy(() -> new S3DirectUploadProperties(true, null).validate(maximum))
            .isInstanceOf(IllegalArgumentException.class);
        for (var invalid : List.of(Duration.ZERO, Duration.ofNanos(-1), maximum.plusNanos(1), maximum.plusSeconds(1))) {
            assertThatThrownBy(() -> new S3DirectUploadProperties(true, invalid).validate(maximum))
                .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(
                () -> new S3DirectUploadProperties(true, Duration.ofSeconds(2)).validate(Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatCode(() -> new S3DirectUploadProperties(true, maximum).validate(maximum)).doesNotThrowAnyException();
        assertThatCode(() -> new S3DirectUploadProperties(false, Duration.ofSeconds(1)).validate(Duration.ofSeconds(1)))
            .doesNotThrowAnyException();
    }

    @Test
    void retainsTheTaskOnOther404AndServerAbortErrors() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        for (var failure : List.of(
                S3Exception.builder()
                    .statusCode(404)
                    .awsErrorDetails(AwsErrorDetails.builder().errorCode("NoSuchBucket").build())
                    .build(),
                S3Exception.builder()
                    .statusCode(500)
                    .awsErrorDetails(AwsErrorDetails.builder().errorCode("NoSuchUpload").build())
                    .build(),
                S3Exception.builder().statusCode(404).build())) {
            when(client.abortMultipartUpload(any(AbortMultipartUploadRequest.class))).thenThrow(failure);
            assertThatThrownBy(() -> ops.abort("tenant", task.uploadId())).isInstanceOf(IOException.class);
            assertThat(metadataPath(task.uploadId())).exists();
        }
    }

    @Test
    void rejectsEachMissingRequiredPersistedTaskField() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        var original = loadMetadata(task.uploadId());
        for (String field : List.of("remoteId", "bucket", "key")) {
            var metadata = new java.util.Properties();
            metadata.putAll(original);
            metadata.remove(field);
            try (var writer = java.nio.file.Files.newBufferedWriter(metadataPath(task.uploadId()),
                    java.nio.charset.StandardCharsets.UTF_8)) {
                metadata.store(writer, null);
            }
            assertThatThrownBy(() -> ops.status("tenant", task.uploadId())).isInstanceOf(IOException.class)
                .hasMessage("Invalid direct upload metadata");
        }
    }

    private static Part part(int number, long size) {
        return Part.builder().partNumber(number).size(size).eTag("etag-" + number).checksumSHA256(CHECKSUM).build();
    }

    @Test
    void rejectsPartsWithMissingOrBlankEtagsBeforeCompletion() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        for (String tag : new String[] { null, " " }) {
            when(client.listParts(any(ListPartsRequest.class)))
                .thenReturn(ListPartsResponse.builder().parts(part(1, 10).toBuilder().eTag(tag).build()).build());
            assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IOException.class);
        }
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    @ParameterizedTest
    @EnumSource(S3ChecksumAlgorithm.class)
    void missingOrWrongAlgorithmChecksumCannotComplete(S3ChecksumAlgorithm algorithm) throws Exception {
        var ops = operations(algorithm);
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(ListPartsResponse.builder()
            .parts(Part.builder()
                .partNumber(S3UploadProtocol.FIRST_PART_NUMBER)
                .size(task.fileSize())
                .eTag("etag")
                .build())
            .build());
        assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IOException.class)
            .hasMessageContaining(algorithm.name());
        var wrong = algorithm == S3ChecksumAlgorithm.SHA256 ? Part.builder().checksumCRC32("AAAAAA==")
                : Part.builder().checksumSHA256(CHECKSUM);
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(ListPartsResponse.builder()
            .parts(wrong.partNumber(S3UploadProtocol.FIRST_PART_NUMBER).size(task.fileSize()).eTag("etag").build())
            .build());
        assertThatThrownBy(() -> ops.complete("tenant", task.uploadId())).isInstanceOf(IOException.class);
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    @Test
    void taskKeepsItsAlgorithmAfterConfigurationChangesAndRejectsMissingAlgorithm() throws Exception {
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(ListPartsResponse.builder().build());
        var crcTask = operations(S3ChecksumAlgorithm.CRC32C).init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        assertThat(operations().status("tenant", crcTask.uploadId()).checksumAlgorithm()).isEqualTo(S3ChecksumAlgorithm.CRC32C);
        try (var signer = S3Presigner.builder().region(Region.US_EAST_1)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "secret"))).build()) {
            var resumed = operations(Clock.fixed(NOW, ZoneOffset.UTC), signer);
            assertThat(resumed.presignPart("tenant", crcTask.uploadId(), S3UploadProtocol.FIRST_PART_NUMBER, "e3069283").headers())
                .containsEntry("x-amz-checksum-crc32c", List.of("4waSgw=="));
            assertThatThrownBy(() -> resumed.presignPart("tenant", crcTask.uploadId(), S3UploadProtocol.FIRST_PART_NUMBER, CHECKSUM_HEX))
                .isInstanceOf(IllegalArgumentException.class);
        }
        var missingAlgorithm = operations().init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        var metadata = loadMetadata(missingAlgorithm.uploadId());
        metadata.remove("checksumAlgorithm");
        try (var writer = java.nio.file.Files.newBufferedWriter(metadataPath(missingAlgorithm.uploadId()), java.nio.charset.StandardCharsets.UTF_8)) {
            metadata.store(writer, null);
        }
        assertThatThrownBy(() -> operations(S3ChecksumAlgorithm.CRC32C).status("tenant", missingAlgorithm.uploadId())).isInstanceOf(IOException.class);
    }

    private DefaultS3DirectUploadOperations operations(S3ChecksumAlgorithm algorithm) throws IOException {
        var uploads = new UploadProperties(true, "s3", root.toString(), DataSize.ofGigabytes(20),
                DataSize.ofMegabytes(8), 100000, DataSize.ofKilobytes(64), 255, Duration.ofHours(24),
                UploadProperties.Resources.defaults());
        return new DefaultS3DirectUploadOperations(client, mock(S3Presigner.class), new DirectUploadRepository(root),
                new S3UploadOptions("bucket", "uploads", S3UploadProtocol.MIN_PART_SIZE, null, null, algorithm),
                uploads, new S3DirectUploadProperties(true, Duration.ofMinutes(15)), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void resignsPartWithUpdatedChecksumWithoutPersistingManifest() throws Exception {
        var ops = operations();
        var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        var first = authorize("tenant", task.uploadId(), S3UploadProtocol.FIRST_PART_NUMBER, CHECKSUM_HEX);
        var retry = authorize("tenant", task.uploadId(), S3UploadProtocol.FIRST_PART_NUMBER, OTHER_CHECKSUM_HEX);
        String other = Base64.getEncoder().encodeToString(HexFormat.of().parseHex(OTHER_CHECKSUM_HEX));
        assertThat(first.headers()).containsEntry(CHECKSUM_HEADER, List.of(CHECKSUM));
        assertThat(retry.headers()).containsEntry(CHECKSUM_HEADER, List.of(other));
        java.util.Properties metadata = loadMetadata(task.uploadId());
        assertThat(metadata.stringPropertyNames()).noneMatch(name -> name.startsWith(MANIFEST_CHECKSUM_PREFIX));
        assertThat(metadata).doesNotContainKey(MANIFEST_COMPLETION_PREPARED);
        when(client.listParts(any(ListPartsRequest.class))).thenReturn(ListPartsResponse.builder()
            .parts(Part.builder()
                .partNumber(S3UploadProtocol.FIRST_PART_NUMBER)
                .size(task.fileSize())
                .eTag("etag")
                .checksumSHA256(other)
                .build())
            .build());
        when(client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class))).thenAnswer(invocation -> {
            when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .eTag("\"tag\"")
                .contentType("application/octet-stream")
                .contentLength(task.fileSize())
                .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, task.uploadId()))
                .build());
            return CompleteMultipartUploadResponse.builder().build();
        });
        assertThat(operations().complete("tenant", task.uploadId()).fileSize()).isEqualTo(task.fileSize());
        var completion = ArgumentCaptor.forClass(CompleteMultipartUploadRequest.class);
        verify(client).completeMultipartUpload(completion.capture());
        assertThat(completion.getValue().multipartUpload().parts().get(0).checksumSHA256()).isEqualTo(other);
    }

    @Test
    void recoversCompletionAfterRestartWithoutManifestState() throws Exception {
        var task = operations().init("tenant", new S3DirectUploadOperations.Request("file.bin", 10));
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .eTag("\"tag\"")
            .contentType("application/octet-stream")
            .contentLength(task.fileSize())
            .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, task.uploadId()))
            .build());
        var ops = operations();
        assertThat(ops.complete("tenant", task.uploadId()).fileSize()).isEqualTo(task.fileSize());
        assertThat(ops.status("tenant", task.uploadId()).completedFile()).isNotNull();
        assertThat(loadMetadata(task.uploadId())).doesNotContainKeys(MANIFEST_COMPLETION_PREPARED,
                MANIFEST_CHECKSUM_PREFIX + S3UploadProtocol.FIRST_PART_NUMBER);
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
    }

    private Path metadataPath(String id) {
        return root.resolve(DirectUploadRepository.scopeKey("tenant")).resolve(id).resolve(TASK_METADATA_FILE);
    }

    private java.util.Properties loadMetadata(String id) throws IOException {
        var metadata = new java.util.Properties();
        try (var reader = java.nio.file.Files.newBufferedReader(metadataPath(id),
                java.nio.charset.StandardCharsets.UTF_8)) {
            metadata.load(reader);
        }
        return metadata;
    }

    private S3DirectUploadOperations.PartUrl authorize(String scope, String id, int number, String hash)
            throws IOException {
        try (var signer = S3Presigner.builder()
            .region(Region.US_EAST_1)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "secret")))
            .build()) {
            return operations(Clock.fixed(NOW, ZoneOffset.UTC), signer).presignPart(scope, id, number, hash);
        }
    }

    private static S3Exception missing() {
        var builder = S3Exception.builder();
        builder.statusCode(404).awsErrorDetails(AwsErrorDetails.builder().errorCode("NoSuchKey").build());
        return (S3Exception) builder.build();
    }

}
