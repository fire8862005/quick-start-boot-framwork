package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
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
        var uploads = new UploadProperties(true, "s3", root.toString(), DataSize.ofGigabytes(20),
                DataSize.ofMegabytes(8), 100000, DataSize.ofKilobytes(64), 255, Duration.ofHours(24));
        return new DefaultS3DirectUploadOperations(client, signer, new DirectUploadRepository(root),
                S3UploadOptions.defaults("bucket"), uploads, new S3DirectUploadProperties(true, Duration.ofMinutes(15)),
                clock);
    }

    private DefaultS3DirectUploadOperations operations() throws IOException {
        return operations(Clock.fixed(NOW, ZoneOffset.UTC), mock(S3Presigner.class));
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

    private static Part part(int number, long size) {
        return Part.builder().partNumber(number).size(size).eTag("etag-" + number).checksumSHA256(CHECKSUM).build();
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
                DataSize.ofMegabytes(8), 100000, DataSize.ofKilobytes(64), 255, Duration.ofHours(24));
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
