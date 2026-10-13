package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import quick.start.boot.upload.DownloadProperties;
import quick.start.boot.upload.DownloadRequest;
import quick.start.boot.upload.StoredFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3DownloadOperationsTest {

    private static final String HASH = "a".repeat(64);

    private static final String KEY = "uploads/" + HASH + "/" + "b".repeat(64);

    private static final Instant NOW = Instant.parse("2026-10-13T00:00:00Z");

    private final S3Client client = mock(S3Client.class);

    private S3Presigner presigner() {
        return S3Presigner.builder()
            .region(Region.US_EAST_1)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("access", "secret")))
            .endpointOverride(URI.create("http://127.0.0.1:9000"))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build();
    }

    private DefaultS3DownloadOperations operations(S3Presigner presigner) {
        return new DefaultS3DownloadOperations(new S3FileStorage(client, S3UploadOptions.defaults("bucket")), presigner,
                S3UploadOptions.defaults("bucket"), new DownloadProperties(true, Duration.ofMinutes(15)),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private DownloadRequest request(String key, String hash) {
        return new DownloadRequest(new StoredFile(URI.create("s3://bucket/" + key), "file.bin", hash,
                new quick.start.boot.upload.FileMetadata(10, "application/pdf",
                        hash == null ? "\"opaque-etag\"" : "\"multipart-etag-2\"", null,
                        hash == null ? null : "version-1")),
                "合同.pdf");
    }

    @Test
    void signsGetWithVersionIfMatchAndDispositionButLeavesRangeUnsigned() throws Exception {
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder().contentType("application/pdf")
            .contentLength(10L).eTag("\"multipart-etag-2\"").versionId("version-1").metadata(Map.of("sha256", HASH)).build());
        try (var presigner = presigner()) {
            var result = operations(presigner).presign(request(KEY, HASH));
            assertThat(result.url().getPath()).isEqualTo("/bucket/" + KEY);
            assertThat(result.url().getQuery()).contains("versionId=version-1", "X-Amz-Expires=900",
                    "response-content-type=application/pdf", "response-content-disposition=");
            assertThat(result.headers()).containsEntry("if-match", java.util.List.of("\"multipart-etag-2\""))
                .doesNotContainKeys("host", "range");
            assertThat(result.eTag()).isEqualTo("\"multipart-etag-2\"");
            assertThat(result.versionId()).isEqualTo("version-1");
            assertThat(result.expiresAt()).isEqualTo(NOW.plusSeconds(900));
        }
    }

    @Test
    void authorizesDirectUploadsWithoutTreatingMultipartEtagAsSha256() throws Exception {
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder().contentType("application/pdf")
            .contentLength(10L).eTag("\"opaque-etag\"").build());
        try (var presigner = presigner()) {
            String directKey = "uploads/direct/" + HASH + "/" + "c".repeat(32);
            var result = operations(presigner).presign(request(directKey, null));
            assertThat(result.eTag()).isEqualTo("\"opaque-etag\"");
            assertThat(result.headers()).containsKey("if-match");
            assertThat(result.versionId()).isNull();
        }
    }

    @Test
    void rejectsOtherBucketsPrefixesAndArbitraryKeysBeforeNetworkAccess() {
        try (var presigner = presigner()) {
            var operations = operations(presigner);
            assertThatThrownBy(() -> operations.presign(request("other/" + HASH + "/" + HASH, HASH)))
                .isInstanceOf(IllegalArgumentException.class);
            var other = new StoredFile(URI.create("s3://other/" + KEY), "file.bin", HASH,
                    new quick.start.boot.upload.FileMetadata(10, "text/plain", "\"tag\"", null, null));
            assertThatThrownBy(() -> operations.presign(new DownloadRequest(other, "file")))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> operations.presign(request("uploads/../../secret", HASH)))
                .isInstanceOf(IllegalArgumentException.class);
            verifyNoInteractions(client);
        }
    }

    @Test
    void refusesChangedMetadataAndPropagatesStorageErrors() {
        try (var presigner = presigner()) {
            var operations = operations(presigner);
            when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder()
                .contentType("application/pdf")
                .contentLength(10L)
                .eTag("\"tag\"")
                .metadata(Map.of("sha256", "c".repeat(64)))
                .build());
            assertThatThrownBy(() -> operations.presign(request(KEY, HASH))).isInstanceOf(IOException.class);
            when(client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(S3Exception.builder().statusCode(403).build());
            assertThatThrownBy(() -> operations.presign(request(KEY, HASH))).isInstanceOf(IOException.class)
                .hasCauseInstanceOf(S3Exception.class);
        }
    }

}
