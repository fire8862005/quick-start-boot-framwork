package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.io.TempDir;

import quick.start.boot.upload.UploadHashes;
import quick.start.boot.upload.UploadRequest;
import quick.start.boot.upload.UploadOperations;
import quick.start.boot.upload.UploadAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

/** 本地 HTTP 协议夹具验证真实 SDK 编解码，不访问外部 S3 账户。 */
class S3UploadHttpTest {

    @TempDir
    Path root;

    @ParameterizedTest
    @EnumSource(S3ChecksumAlgorithm.class)
    void actualSdkPublishesMultipartAndRecoversCompletionByHead(S3ChecksumAlgorithm algorithm) throws Exception {
        byte[] content = "真实 SDK 上传校验".getBytes(StandardCharsets.UTF_8);
        String hash = UploadHashes.sha256(new ByteArrayInputStream(content));
        String checksum = algorithm.calculate(new ByteArrayInputStream(content));
        String checksumHeader = "x-amz-checksum-" + algorithm.name().toLowerCase(java.util.Locale.ROOT);
        AtomicReference<byte[]> uploaded = new AtomicReference<>();
        AtomicReference<String> metadata = new AtomicReference<>();
        AtomicReference<String> completionXml = new AtomicReference<>();
        AtomicBoolean completed = new AtomicBoolean();
        AtomicInteger creations = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                String method = exchange.getRequestMethod();
                String query = exchange.getRequestURI().getRawQuery();
                if (method.equals("HEAD")) {
                    if (completed.get()) {
                        exchange.getResponseHeaders().set("Content-Length", Integer.toString(uploaded.get().length));
                        exchange.getResponseHeaders().set("x-amz-meta-sha256", metadata.get());
                        exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
                        exchange.getResponseHeaders().set("ETag", "\"final-etag\"");
                    }
                    exchange.sendResponseHeaders(completed.get() ? 200 : 404, -1);
                }
                else if (method.equals("POST") && query != null && query.contains("uploads")) {
                    metadata.set(exchange.getRequestHeaders().getFirst("x-amz-meta-sha256"));
                    creations.incrementAndGet();
                    respond(exchange, "<InitiateMultipartUploadResult><Bucket>bucket</Bucket>"
                            + "<Key>object</Key><UploadId>remote-id</UploadId></InitiateMultipartUploadResult>");
                }
                else if (method.equals("PUT")) {
                    assertThat(exchange.getRequestHeaders().getFirst(checksumHeader)).isEqualTo(checksum);
                    uploaded.set(exchange.getRequestBody().readAllBytes());
                    exchange.getResponseHeaders().set("ETag", "\"part-etag\"");
                    exchange.getResponseHeaders().set(checksumHeader, checksum);
                    exchange.sendResponseHeaders(200, -1);
                }
                else if (method.equals("POST") && query != null && query.contains("uploadId")) {
                    completionXml.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    completed.set(true);
                    respond(exchange, "<CompleteMultipartUploadResult><Bucket>bucket</Bucket>"
                            + "<Key>object</Key><ETag>\"final-etag\"</ETag></CompleteMultipartUploadResult>");
                }
                else {
                    exchange.sendResponseHeaders(500, -1);
                }
            }
            finally {
                exchange.close();
            }
        });
        server.start();
        try (S3Client client = S3Client.builder()
            .endpointOverride(URI.create("http://127.0.0.1:" + server.getAddress().getPort()))
            .region(Region.US_EAST_1)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
            .serviceConfiguration(
                    S3Configuration.builder().pathStyleAccessEnabled(true).chunkedEncodingEnabled(false).build())
            .overrideConfiguration(ClientOverrideConfiguration.builder()
                .apiCallTimeout(Duration.ofSeconds(10))
                .apiCallAttemptTimeout(Duration.ofSeconds(5))
                .build())
            .build()) {
            new ApplicationContextRunner()
                .withConfiguration(
                        AutoConfigurations.of(UploadAutoConfiguration.class, S3UploadAutoConfiguration.class))
                .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                        "quick.start.boot.upload.workspace=" + root, "quick.start.boot.upload.s3.bucket=bucket",
                        "quick.start.boot.upload.s3.checksum-algorithm=" + algorithm)
                .withBean(S3Client.class, () -> client)
                .run(context -> {
                    assertThat(context).hasSingleBean(UploadOperations.class);
                    var service = context.getBean(UploadOperations.class);
                    var request = new UploadRequest("示例.txt", content.length, hash, 8);
                    var task = service.init("tenant:1/user:2", request);
                    assertThat(task.completed()).isFalse();
                    for (int i = UploadOperations.FIRST_CHUNK_NUMBER; i <= task.totalChunks(); i++) {
                        int offset = Math.toIntExact((i - UploadOperations.FIRST_CHUNK_NUMBER) * task.chunkSize());
                        try (var input = new ByteArrayInputStream(content, offset,
                                Math.min(Math.toIntExact(task.chunkSize()), content.length - offset))) {
                            service.uploadChunk("tenant:1/user:2", task.uploadId(), i, input, null);
                        }
                    }
                    var result = service.complete("tenant:1/user:2", task.uploadId());
                    assertThat(uploaded.get()).isEqualTo(content);
                    assertThat(metadata.get()).isEqualTo(hash);
                    assertThat(completionXml.get()).contains("<PartNumber>1</PartNumber>",
                            "<Checksum" + algorithm.name() + ">" + checksum);
                    assertThat(result.location().getScheme()).isEqualTo("s3");
                    assertThat(service.init("tenant:1/user:2", request).completed()).isTrue();
                    assertThat(service.complete("tenant:1/user:2", task.uploadId())).isEqualTo(result);
                    assertThat(creations.get()).isEqualTo(1);
                    try (var files = Files.walk(root)) {
                        assertThat(files.filter(p -> p.getFileName().toString().endsWith(".part")).count()).isZero();
                    }
                });
        }
        finally {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/xml");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

}
