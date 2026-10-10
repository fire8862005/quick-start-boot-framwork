package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;
import quick.start.boot.core.upload.UploadAutoConfiguration;
import quick.start.boot.core.upload.UploadHashes;
import quick.start.boot.core.upload.UploadOperations;
import quick.start.boot.core.upload.UploadRequest;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;

/** 真实 S3 服务兼容测试；显式指定 endpoint 才运行，只操作本次新建的独立测试桶。 */
@EnabledIfSystemProperty(named = S3StorageCompatibilityTest.ENDPOINT_PROPERTY, matches = "https?://.+")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class S3StorageCompatibilityTest {

    static final String ENDPOINT_PROPERTY = "s3.compat.endpoint";

    private static final String ALGORITHM_PROPERTY = "s3.compat.checksum-algorithm";

    private static final S3ChecksumAlgorithm ALGORITHM = S3ChecksumAlgorithm
        .valueOf(System.getProperty(ALGORITHM_PROPERTY, S3UploadProperties.DEFAULT_CHECKSUM_ALGORITHM));

    private static final String ACCESS_KEY = "upload-compat-access";

    private static final String SECRET_KEY = "upload-compat-secret";

    private static final String BUCKET_PREFIX = "upload-compat-";

    private static final String SCOPE = "compatibility-tenant";

    private static final String FILE_NAME = "compatibility.bin";

    private static final String CHECKSUM_HEADER = "x-amz-checksum-"
            + ALGORITHM.name().toLowerCase(java.util.Locale.ROOT);

    private static final String OBJECT_PATH_PREFIX = "/";

    private static final String TASK_LOCK_FILE = "task.lock";

    private static final String TASK_METADATA_FILE = "task.properties";

    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(30);

    private static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(10);

    private static final int FINAL_PART_BYTES = 37;

    private static final long CLIENT_CHUNK_BYTES = DataSize.ofMegabytes(2).toBytes();

    @TempDir
    Path workspace;

    private S3Client client;

    private String bucket;

    private boolean bucketCreated;

    @BeforeAll
    void createIsolatedBucket() {
        client = S3Client.builder()
            .region(Region.US_EAST_1)
            .endpointOverride(URI.create(System.getProperty(ENDPOINT_PROPERTY)))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(ACCESS_KEY, SECRET_KEY)))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .overrideConfiguration(ClientOverrideConfiguration.builder()
                .apiCallTimeout(CALL_TIMEOUT)
                .apiCallAttemptTimeout(ATTEMPT_TIMEOUT)
                .build())
            .build();
        bucket = BUCKET_PREFIX + UUID.randomUUID().toString().replace("-", "");
        client.createBucket(request -> request.bucket(bucket));
        bucketCreated = true;
    }

    @AfterAll
    void removeOnlyOwnedBucket() {
        if (client == null) {
            return;
        }
        try {
            if (bucketCreated) {
                for (var page : client.listMultipartUploadsPaginator(request -> request.bucket(bucket))) {
                    for (var upload : page.uploads()) {
                        client.abortMultipartUpload(
                                request -> request.bucket(bucket).key(upload.key()).uploadId(upload.uploadId()));
                    }
                }
                for (var page : client.listObjectsV2Paginator(request -> request.bucket(bucket))) {
                    for (var object : page.contents()) {
                        client.deleteObject(request -> request.bucket(bucket).key(object.key()));
                    }
                }
                client.deleteBucket(request -> request.bucket(bucket));
            }
        }
        finally {
            client.close();
        }
    }

    private ApplicationContextRunner runner(Path root) {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UploadAutoConfiguration.class, S3UploadAutoConfiguration.class))
            .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                    "quick.start.boot.upload.workspace=" + root,
                    "quick.start.boot.upload.s3.endpoint=" + System.getProperty(ENDPOINT_PROPERTY),
                    "quick.start.boot.upload.s3.bucket=" + bucket,
                    "quick.start.boot.upload.s3.region=" + Region.US_EAST_1.id(),
                    "quick.start.boot.upload.s3.path-style=true", "quick.start.boot.upload.s3.access-key=" + ACCESS_KEY,
                    "quick.start.boot.upload.s3.secret-key=" + SECRET_KEY,
                    "quick.start.boot.upload.s3.checksum-algorithm=" + ALGORITHM,
                    "quick.start.boot.upload.s3.part-size=" + S3UploadProtocol.MIN_PART_SIZE + "B",
                    "quick.start.boot.upload.s3.api-call-timeout=" + CALL_TIMEOUT,
                    "quick.start.boot.upload.s3.api-call-attempt-timeout=" + ATTEMPT_TIMEOUT,
                    "quick.start.boot.upload.s3.direct.enabled=true");
    }

    @Test
    void serverUploadPublishesMultiplePartsAndSupportsHashDeduplication() throws Exception {
        byte[] content = multipartContent();
        String hash = hash(content);
        runner(workspace.resolve("server")).run(context -> {
            assertThat(context).hasNotFailed();
            var uploads = context.getBean(UploadOperations.class);
            var request = new UploadRequest(FILE_NAME, content.length, hash, CLIENT_CHUNK_BYTES);
            var task = uploads.init(SCOPE, request);
            for (int number = UploadOperations.FIRST_CHUNK_NUMBER; number <= task.totalChunks(); number++) {
                int from = Math.toIntExact((number - UploadOperations.FIRST_CHUNK_NUMBER) * CLIENT_CHUNK_BYTES);
                byte[] chunk = Arrays.copyOfRange(content, from,
                        Math.min(content.length, Math.toIntExact(from + CLIENT_CHUNK_BYTES)));
                uploads.uploadChunk(SCOPE, task.uploadId(), number, new ByteArrayInputStream(chunk), hash(chunk));
            }
            var result = uploads.complete(SCOPE, task.uploadId());
            assertThat(read(result.location())).isEqualTo(content);
            assertThat(result.sha256()).isEqualTo(hash);
            assertThat(uploads.complete(SCOPE, task.uploadId())).isEqualTo(result);
            assertThat(uploads.init(SCOPE, request).completed()).isTrue();
        });
    }

    @Test
    void serverUploadSupportsEmptyObjectWithSha256Metadata() throws Exception {
        byte[] empty = new byte[0];
        runner(workspace.resolve("empty")).run(context -> {
            assertThat(context).hasNotFailed();
            var uploads = context.getBean(UploadOperations.class);
            var task = uploads.init(SCOPE, new UploadRequest(FILE_NAME, empty.length, hash(empty), CLIENT_CHUNK_BYTES));
            var result = uploads.complete(SCOPE, task.uploadId());
            assertThat(read(result.location())).isEmpty();
            assertThat(result.sha256()).isEqualTo(hash(empty));
        });
    }

    @Test
    void directUploadResumesAfterRestartAndCompletesOutOfOrderParts() throws Exception {
        byte[] content = multipartContent();
        Path root = workspace.resolve("direct");
        var task = new java.util.concurrent.atomic.AtomicReference<S3DirectUploadOperations.Status>();
        runner(root).run(context -> {
            assertThat(context).hasNotFailed();
            var uploads = context.getBean(S3DirectUploadOperations.class);
            task.set(uploads.init(SCOPE, new S3DirectUploadOperations.Request(FILE_NAME, content.length)));
            int last = task.get().totalParts();
            byte[] lastPart = range(content, task.get().partSize(), last);
            assertThat(put(uploads.presignPart(SCOPE, task.get().uploadId(), last, checksumHex(lastPart)), lastPart,
                    Map.of())
                .statusCode()).isEqualTo(HttpStatus.OK.value());
            assertThat(uploads.status(SCOPE, task.get().uploadId()).uploadedParts())
                .extracting(S3DirectUploadOperations.Part::partNumber)
                .containsExactly(last);
            assertThatThrownBy(() -> uploads.complete(SCOPE, task.get().uploadId()))
                .isInstanceOf(IllegalStateException.class);
        });
        runner(root).run(context -> {
            assertThat(context).hasNotFailed();
            var uploads = context.getBean(S3DirectUploadOperations.class);
            var resumed = uploads.status(SCOPE, task.get().uploadId());
            assertThat(resumed.uploadedParts()).hasSize(1);
            for (int number = S3UploadProtocol.FIRST_PART_NUMBER; number < resumed.totalParts(); number++) {
                byte[] part = range(content, resumed.partSize(), number);
                assertThat(
                        put(uploads.presignPart(SCOPE, resumed.uploadId(), number, checksumHex(part)), part, Map.of())
                            .statusCode())
                    .isEqualTo(HttpStatus.OK.value());
            }
            assertThat(uploads.status(SCOPE, resumed.uploadId()).uploadedParts()).hasSize(resumed.totalParts())
                .allSatisfy(part -> {
                    assertThat(part.checksum()).as("ListParts must return each part's %s checksum", ALGORITHM)
                        .isNotNull();
                    assertThat(ALGORITHM.valid(part.checksum())).isTrue();
                });
            var result = uploads.complete(SCOPE, resumed.uploadId());
            assertThat(read(result.location())).isEqualTo(content);
            assertThat(uploads.complete(SCOPE, resumed.uploadId())).isEqualTo(result);
            assertThat(uploads.status(SCOPE, resumed.uploadId()).completedFile()).isEqualTo(result);
        });
        try (var paths = Files.walk(root)) {
            assertThat(paths.filter(Files::isRegularFile).map(path -> path.getFileName().toString()))
                .allSatisfy(name -> assertThat(name).isIn(TASK_LOCK_FILE, TASK_METADATA_FILE));
        }
    }

    @Test
    void objectStorageRejectsCorruptedContentAndAlteredSignedChecksum() throws Exception {
        byte[] content = new byte[FINAL_PART_BYTES];
        byte[] corrupted = content.clone();
        corrupted[0] = 1;
        runner(workspace.resolve("checksum")).run(context -> {
            assertThat(context).hasNotFailed();
            var uploads = context.getBean(S3DirectUploadOperations.class);
            var task = uploads.init(SCOPE, new S3DirectUploadOperations.Request(FILE_NAME, content.length));
            var signed = uploads.presignPart(SCOPE, task.uploadId(), S3UploadProtocol.FIRST_PART_NUMBER,
                    checksumHex(content));
            var badContent = put(signed, corrupted, Map.of());
            assertThat(badContent.statusCode()).as("Corrupted payload must be rejected: %s", badContent.body())
                .isEqualTo(HttpStatus.BAD_REQUEST.value());
            String changed = ALGORITHM.calculate(new ByteArrayInputStream(corrupted));
            var badHeader = put(signed, content, Map.of(CHECKSUM_HEADER, changed));
            assertThat(badHeader.statusCode()).as("Changed signed checksum must be rejected: %s", badHeader.body())
                .isEqualTo(HttpStatus.FORBIDDEN.value());
            assertThat(uploads.status(SCOPE, task.uploadId()).uploadedParts()).isEmpty();
            assertThat(put(signed, content, Map.of()).statusCode()).isEqualTo(HttpStatus.OK.value());
            assertThat(uploads.status(SCOPE, task.uploadId()).uploadedParts()).hasSize(1);
            uploads.abort(SCOPE, task.uploadId());
        });
    }

    @Test
    void abortRemovesRemoteMultipartAndIsIdempotent() {
        runner(workspace.resolve("abort")).run(context -> {
            assertThat(context).hasNotFailed();
            var uploads = context.getBean(S3DirectUploadOperations.class);
            var task = uploads.init(SCOPE, new S3DirectUploadOperations.Request(FILE_NAME, FINAL_PART_BYTES));
            assertThat(client.listMultipartUploads(request -> request.bucket(bucket)).uploads())
                .anySatisfy(upload -> assertThat(upload.key()).endsWith(task.uploadId()));
            uploads.abort(SCOPE, task.uploadId());
            uploads.abort(SCOPE, task.uploadId());
            assertThat(client.listMultipartUploads(request -> request.bucket(bucket)).uploads())
                .noneSatisfy(upload -> assertThat(upload.key()).endsWith(task.uploadId()));
            assertThatThrownBy(() -> uploads.status(SCOPE, task.uploadId()))
                .isInstanceOf(IllegalArgumentException.class);
        });
    }

    private byte[] read(URI location) {
        return client
            .getObjectAsBytes(GetObjectRequest.builder()
                .bucket(location.getHost())
                .key(location.getPath().substring(OBJECT_PATH_PREFIX.length()))
                .build())
            .asByteArray();
    }

    private static byte[] multipartContent() {
        byte[] content = new byte[Math.toIntExact(S3UploadProtocol.MIN_PART_SIZE) + FINAL_PART_BYTES];
        Arrays.fill(content, (byte) FINAL_PART_BYTES);
        content[content.length - 1] = 0;
        return content;
    }

    private static byte[] range(byte[] content, long size, int number) {
        int from = Math.toIntExact((number - S3UploadProtocol.FIRST_PART_NUMBER) * size);
        return Arrays.copyOfRange(content, from, Math.min(content.length, Math.toIntExact(from + size)));
    }

    private static String hash(byte[] content) throws java.io.IOException {
        return UploadHashes.sha256(new ByteArrayInputStream(content));
    }

    private static String checksumHex(byte[] content) throws java.io.IOException {
        return HexFormat.of()
            .formatHex(Base64.getDecoder().decode(ALGORITHM.calculate(new ByteArrayInputStream(content))));
    }

    private static HttpResponse<String> put(S3DirectUploadOperations.PartUrl signed, byte[] content,
            Map<String, String> overrides) throws Exception {
        var request = HttpRequest.newBuilder(signed.url())
            .timeout(CALL_TIMEOUT)
            .PUT(HttpRequest.BodyPublishers.ofByteArray(content));
        signed.headers().forEach((name, values) -> {
            if (!name.equalsIgnoreCase(HttpHeaders.HOST) && !name.equalsIgnoreCase(HttpHeaders.CONTENT_LENGTH)) {
                values.forEach(value -> request.header(name, overrides.getOrDefault(name, value)));
            }
        });
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

}
