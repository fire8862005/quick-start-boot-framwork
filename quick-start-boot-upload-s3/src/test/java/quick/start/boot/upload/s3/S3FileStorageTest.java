package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import quick.start.boot.upload.UploadHashes;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;

class S3FileStorageTest {

    @TempDir
    Path root;

    private final S3Client client = mock(S3Client.class);

    private static final String KEY = "a".repeat(64) + "/" + "b".repeat(64);

    @ParameterizedTest
    @EnumSource(S3ChecksumAlgorithm.class)
    void missingChecksumResponseAbortsInsteadOfDowngrading(S3ChecksumAlgorithm algorithm) throws Exception {
        byte[] content = "123456789".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        Path file = Files.write(root.resolve("verified"), content);
        var storage = new S3FileStorage(client,
                new S3UploadOptions("bucket", "uploads", S3UploadProtocol.MIN_PART_SIZE, null, null, algorithm));
        when(client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
            .thenReturn(CreateMultipartUploadResponse.builder().uploadId("remote-id").build());
        when(client.uploadPart(any(UploadPartRequest.class), any(RequestBody.class)))
            .thenReturn(UploadPartResponse.builder().eTag("etag").build());
        assertThatThrownBy(
                () -> storage.store(KEY, file, content.length, hash(content), "application/octet-stream", "file.bin"))
            .isInstanceOf(IOException.class)
            .cause()
            .hasMessageContaining(algorithm.name());
        verify(client).abortMultipartUpload(any(AbortMultipartUploadRequest.class));
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
        assertThat(file).exists();
    }

    @Test
    void uploadsOrderedRangesWithChecksumsAndReplayableStreams() throws Exception {
        int partSize = (int) S3UploadOptions.MIN_PART_SIZE;
        byte[] bytes = new byte[partSize + 17];
        Arrays.fill(bytes, 0, partSize, (byte) 7);
        Arrays.fill(bytes, partSize, bytes.length, (byte) 9);
        Path file = Files.write(root.resolve("verified"), bytes);
        String hash = hash(bytes);
        var options = new S3UploadOptions("bucket", "/folder 空间/", partSize, ServerSideEncryption.AWS_KMS, "kms-id");
        var storage = new S3FileStorage(client, options);
        when(client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
            .thenReturn(CreateMultipartUploadResponse.builder().uploadId("remote-id").build());
        var uploaded = new ArrayList<Integer>();
        when(client.uploadPart(any(UploadPartRequest.class), any(RequestBody.class))).thenAnswer(invocation -> {
            UploadPartRequest request = invocation.getArgument(0);
            RequestBody body = invocation.getArgument(1);
            int start = (request.partNumber() - 1) * partSize;
            byte[] expected = Arrays.copyOfRange(bytes, start, Math.min(start + partSize, bytes.length));
            // 同一 RequestBody 的重试不得复用已消费的流，也不能越过当前分段范围。
            for (int retry = 0; retry < 2; retry++) {
                try (var input = body.contentStreamProvider().newStream()) {
                    assertThat(input.readAllBytes()).isEqualTo(expected);
                }
            }
            assertThat(request.contentLength()).isEqualTo(expected.length);
            assertThat(request.checksumSHA256())
                .isEqualTo(Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hash(expected))));
            uploaded.add(request.partNumber());
            return UploadPartResponse.builder()
                .eTag("etag-" + request.partNumber())
                .checksumSHA256(request.checksumSHA256())
                .build();
        });
        when(client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class)))
            .thenReturn(CompleteMultipartUploadResponse.builder().build());
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .contentLength((long) bytes.length)
            .contentType("application/pdf")
            .eTag("\"tag\"")
            .metadata(Map.of("sha256", hash))
            .build());
        var result = storage.store(KEY, file, bytes.length, hash, "application/pdf", "file.bin");
        assertThat(result.location().getScheme()).isEqualTo("s3");
        assertThat(result.location().getPath()).isEqualTo("/folder 空间/" + KEY);
        assertThat(result.fileSize()).isEqualTo(bytes.length);
        assertThat(storage.metadata(result)).isEqualTo(result.metadata());
        assertThat(result.fileName()).isEqualTo("file.bin");
        assertThat(uploaded).containsExactly(1, 2);
        var creation = ArgumentCaptor.forClass(CreateMultipartUploadRequest.class);
        verify(client).createMultipartUpload(creation.capture());
        assertThat(creation.getValue().metadata()).containsEntry("sha256", hash);
        assertThat(creation.getValue().contentType()).isEqualTo("application/pdf");
        assertThat(creation.getValue().serverSideEncryption()).isEqualTo(ServerSideEncryption.AWS_KMS);
        assertThat(creation.getValue().ssekmsKeyId()).isEqualTo("kms-id");
        var completion = ArgumentCaptor.forClass(CompleteMultipartUploadRequest.class);
        verify(client).completeMultipartUpload(completion.capture());
        assertThat(completion.getValue().multipartUpload().parts()).extracting(p -> p.partNumber())
            .containsExactly(1, 2);
        verify(client, never()).abortMultipartUpload(any(AbortMultipartUploadRequest.class));
    }

    @Test
    void failedPartAbortsRemoteUploadAndRetainsAbortFailure() throws Exception {
        Path file = Files.write(root.resolve("verified"), new byte[] { 1 });
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        when(client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
            .thenReturn(CreateMultipartUploadResponse.builder().uploadId("remote-id").build());
        var failure = SdkClientException.create("connection lost");
        when(client.uploadPart(any(UploadPartRequest.class), any(RequestBody.class))).thenThrow(failure);
        when(client.abortMultipartUpload(any(AbortMultipartUploadRequest.class)))
            .thenThrow(SdkClientException.create("abort failed"));
        assertThatThrownBy(
                () -> storage.store(KEY, file, 1, hash(new byte[] { 1 }), "application/octet-stream", "file.bin"))
            .isInstanceOf(IOException.class)
            .hasCause(failure);
        assertThat(failure.getSuppressed()).hasSize(1);
        verify(client, never()).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
        var abort = ArgumentCaptor.forClass(AbortMultipartUploadRequest.class);
        verify(client).abortMultipartUpload(abort.capture());
        assertThat(abort.getValue().uploadId()).isEqualTo("remote-id");
        assertThat(file).exists();
    }

    @Test
    void failedCompletionAlsoAbortsAndCannotReportSuccess() throws Exception {
        Path file = Files.write(root.resolve("verified"), new byte[] { 1 });
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        when(client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
            .thenReturn(CreateMultipartUploadResponse.builder().uploadId("remote-id").build());
        when(client.uploadPart(any(UploadPartRequest.class), any(RequestBody.class)))
            .thenReturn(UploadPartResponse.builder()
                .eTag("etag")
                .checksumSHA256(S3ChecksumAlgorithm.SHA256.calculate(new ByteArrayInputStream(new byte[] { 1 })))
                .build());
        when(client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class)))
            .thenThrow(SdkClientException.create("complete failed"));
        assertThatThrownBy(
                () -> storage.store(KEY, file, 1, hash(new byte[] { 1 }), "application/octet-stream", "file.bin"))
            .isInstanceOf(IOException.class);
        verify(client).abortMultipartUpload(any(AbortMultipartUploadRequest.class));
    }

    @Test
    void onlyNotFoundIsAMissAndForbiddenOrCorruptObjectsFail() throws Exception {
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        String hash = hash(new byte[] { 1 });
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(S3Exception.builder().statusCode(404).build());
        assertThat(storage.find(KEY, 1, hash, "application/octet-stream", "file.bin")).isEmpty();
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(S3Exception.builder().statusCode(403).build());
        assertThatThrownBy(() -> storage.find(KEY, 1, hash, "application/octet-stream", "file.bin"))
            .isInstanceOf(IOException.class);
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(S3Exception.builder()
            .statusCode(404)
            .awsErrorDetails(AwsErrorDetails.builder().errorCode("NoSuchBucket").build())
            .build());
        assertThatThrownBy(() -> storage.find(KEY, 1, hash, "application/octet-stream", "file.bin"))
            .isInstanceOf(IOException.class);
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .contentLength(1L)
            .contentType("application/octet-stream")
            .eTag("\"tag\"")
            .metadata(Map.of("sha256", hash))
            .build());
        assertThat(storage.find(KEY, 1, hash, "application/octet-stream", "file.bin")).isPresent();
        assertThatThrownBy(() -> storage.find(KEY, 2, hash, "application/octet-stream", "file.bin"))
            .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> storage.find(KEY, 1, "c".repeat(64), "application/octet-stream", "file.bin"))
            .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> storage.find(KEY, 1, hash, "application/pdf", "file.bin"))
            .isInstanceOf(IOException.class)
            .hasMessageContaining("content type");
    }

    @Test
    void storesEmptyFileWithoutMultipartAndValidatesConfiguration() throws Exception {
        Path file = Files.write(root.resolve("empty"), new byte[0]);
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        when(client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
            .thenReturn(PutObjectResponse.builder()
                .checksumSHA256(S3ChecksumAlgorithm.SHA256.calculate(new ByteArrayInputStream(new byte[0])))
                .build());
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .contentLength(0L)
            .contentType("image/png")
            .eTag("\"tag\"")
            .metadata(Map.of("sha256", hash(new byte[0])))
            .build());
        storage.store(KEY, file, 0, hash(new byte[0]), "image/png", "file.bin");
        var put = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(client).putObject(put.capture(), any(RequestBody.class));
        assertThat(put.getValue().contentType()).isEqualTo("image/png");
        verify(client, never()).createMultipartUpload(any(CreateMultipartUploadRequest.class));
        assertThatThrownBy(() -> new S3UploadOptions("bucket", "uploads", 1024, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new S3UploadOptions("bucket", "uploads", S3UploadOptions.MIN_PART_SIZE, null, "kms"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                () -> storage.find("../../bad", 0, hash(new byte[0]), "application/octet-stream", "file.bin"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private static String hash(byte[] bytes) throws IOException {
        return UploadHashes.sha256(new ByteArrayInputStream(bytes));
    }

    @Test
    void rangeStreamRestoresItsRemainingBytesAfterReset() throws Exception {
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        var snapshot = new quick.start.boot.upload.FileMetadata(10, "text/plain", "\"tag\"", null, null);
        var file = new quick.start.boot.upload.StoredFile(java.net.URI.create("s3://bucket/uploads/" + KEY), "file.bin",
                null, snapshot);
        var remote = org.mockito.Mockito.spy(new software.amazon.awssdk.core.ResponseInputStream<>(
                software.amazon.awssdk.services.s3.model.GetObjectResponse.builder()
                    .contentLength(3L)
                    .contentRange("bytes 4-6/10")
                    .eTag("\"tag\"")
                    .build(),
                new ByteArrayInputStream(new byte[] { 52, 53, 54 })));
        when(client.getObject(any(software.amazon.awssdk.services.s3.model.GetObjectRequest.class))).thenReturn(remote);
        try (var input = storage.open(file, snapshot, 4, 3)) {
            assertThat(input.markSupported()).isTrue();
            assertThat(input.read()).isEqualTo(52);
            input.mark(3);
            assertThat(input.skip(2)).isEqualTo(2);
            assertThat(input.read()).isEqualTo(-1);
            input.reset();
            assertThat(input.readAllBytes()).isEqualTo(new byte[] { 53, 54 });
        }
        verify(remote).close();
        verify(remote, never()).abort();
    }

    @Test
    void refusesSameSizeReplacementAndTypeMutationAgainstCompletedRecord() throws Exception {
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        var head = HeadObjectResponse.builder()
            .contentLength(10L)
            .contentType("text/plain")
            .eTag("\"original\"")
            .build();
        var file = new quick.start.boot.upload.StoredFile(java.net.URI.create("s3://bucket/uploads/" + KEY), "file.txt",
                null, S3FileStorage.representation(head, "text/plain"));
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(head);
        assertThat(storage.metadata(file)).isEqualTo(file.metadata());
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(head.toBuilder().eTag("\"replaced\"").build());
        assertThatThrownBy(() -> storage.metadata(file)).isInstanceOf(IOException.class)
            .hasMessageContaining("changed");
        when(client.headObject(any(HeadObjectRequest.class)))
            .thenReturn(head.toBuilder().contentType("application/pdf").build());
        assertThatThrownBy(() -> storage.metadata(file)).isInstanceOf(IOException.class)
            .hasMessageContaining("content type");
    }

    @Test
    void metadataAndRangeReadPinVersionAndRejectWrongRemoteRepresentation() throws Exception {
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        var file = new quick.start.boot.upload.StoredFile(java.net.URI.create("s3://bucket/uploads/" + KEY), "file.bin",
                null, new quick.start.boot.upload.FileMetadata(10, "application/pdf", "\"tag\"", null, "version-1"));
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
            .contentLength(10L)
            .eTag("\"tag\"")
            .versionId("version-1")
            .contentType("application/pdf")
            .build());
        var snapshot = storage.metadata(file);
        var head = ArgumentCaptor.forClass(HeadObjectRequest.class);
        verify(client).headObject(head.capture());
        assertThat(head.getValue().versionId()).isEqualTo("version-1");
        assertThat(snapshot.contentType()).isEqualTo("application/pdf");
        var remote = org.mockito.Mockito.spy(new software.amazon.awssdk.core.ResponseInputStream<>(
                software.amazon.awssdk.services.s3.model.GetObjectResponse.builder()
                    .contentLength(3L)
                    .contentRange("bytes 4-6/10")
                    .eTag("\"tag\"")
                    .versionId("version-1")
                    .build(),
                new ByteArrayInputStream(new byte[] { 52, 53, 54 })));
        when(client.getObject(any(software.amazon.awssdk.services.s3.model.GetObjectRequest.class))).thenReturn(remote);
        try (var input = storage.open(file, snapshot, 4, 3)) {
            assertThat(input.readAllBytes()).isEqualTo(new byte[] { 52, 53, 54 });
        }
        verify(remote).close();
        verify(remote, never()).abort();
        var get = ArgumentCaptor.forClass(software.amazon.awssdk.services.s3.model.GetObjectRequest.class);
        verify(client).getObject(get.capture());
        assertThat(get.getValue().range()).isEqualTo("bytes=4-6");
        assertThat(get.getValue().ifMatch()).isEqualTo("\"tag\"");
        assertThat(get.getValue().versionId()).isEqualTo("version-1");
        var wrong = org.mockito.Mockito.spy(new software.amazon.awssdk.core.ResponseInputStream<>(
                remote.response().toBuilder().versionId("version-2").build(), new ByteArrayInputStream(new byte[3])));
        when(client.getObject(any(software.amazon.awssdk.services.s3.model.GetObjectRequest.class))).thenReturn(wrong);
        assertThatThrownBy(() -> storage.open(file, snapshot, 4, 3)).isInstanceOf(IOException.class);
        verify(wrong).abort();
        when(client.headObject(any(HeadObjectRequest.class)))
            .thenReturn(HeadObjectResponse.builder().contentLength(10L).eTag("\"tag\"").versionId("version-2").build());
        assertThatThrownBy(() -> storage.metadata(file)).isInstanceOf(IOException.class);
    }

    @Test
    void interruptedReadAbortsAndRemoteFailuresRemainErrors() throws Exception {
        var storage = new S3FileStorage(client, S3UploadOptions.defaults("bucket"));
        var file = new quick.start.boot.upload.StoredFile(java.net.URI.create("s3://bucket/uploads/" + KEY), "file.bin",
                null, new quick.start.boot.upload.FileMetadata(10, "text/plain", "\"tag\"", null, null));
        var snapshot = new quick.start.boot.upload.FileMetadata(10, "text/plain", "\"tag\"", null, null);
        var remote = org.mockito.Mockito.spy(new software.amazon.awssdk.core.ResponseInputStream<>(
                software.amazon.awssdk.services.s3.model.GetObjectResponse.builder()
                    .contentLength(10L)
                    .contentRange("bytes 0-9/10")
                    .eTag("\"tag\"")
                    .build(),
                new ByteArrayInputStream(new byte[10])));
        when(client.getObject(any(software.amazon.awssdk.services.s3.model.GetObjectRequest.class))).thenReturn(remote);
        try (var input = storage.open(file, snapshot, 0, 10)) {
            assertThat(input.read()).isZero();
        }
        verify(remote).abort();
        verify(remote, never()).close();
        when(client.getObject(any(software.amazon.awssdk.services.s3.model.GetObjectRequest.class)))
            .thenThrow(S3Exception.builder().statusCode(412).build());
        assertThatThrownBy(() -> storage.open(file, snapshot, 0, 10)).isInstanceOf(IOException.class)
            .hasCauseInstanceOf(S3Exception.class);
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(SdkClientException.create("disconnected"));
        assertThatThrownBy(() -> storage.metadata(file)).isInstanceOf(IOException.class);
    }

}
