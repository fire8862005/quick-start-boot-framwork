package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.upload.UploadAutoConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** 真实 SDK 和预签名 PUT 验证协议流程；本地夹具不代替真实对象存储兼容测试。 */
class S3DirectUploadHttpTest {

    @TempDir
    Path root;

    @ParameterizedTest
    @EnumSource(S3ChecksumAlgorithm.class)
    void configuredCredentialsSignDirectPutAndServerCompletesFromListParts(S3ChecksumAlgorithm algorithm)
            throws Exception {
        byte[] content = "客户端直传分段".getBytes(StandardCharsets.UTF_8);
        String checksum = algorithm.calculate(new ByteArrayInputStream(content));
        String hash = HexFormat.of().formatHex(Base64.getDecoder().decode(checksum));
        String checksumHeader = "x-amz-checksum-" + algorithm.name().toLowerCase(java.util.Locale.ROOT);
        String checksumElement = "Checksum" + algorithm.name();
        var metadata = new AtomicReference<String>();
        var uploaded = new AtomicReference<byte[]>();
        var putQuery = new AtomicReference<String>();
        var putChecksum = new AtomicReference<String>();
        var completed = new AtomicBoolean();
        var completionXml = new AtomicReference<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                String method = exchange.getRequestMethod();
                String query = exchange.getRequestURI().getRawQuery();
                if (method.equals("HEAD")) {
                    if (completed.get()) {
                        exchange.getResponseHeaders().set("Content-Length", Integer.toString(content.length));
                        exchange.getResponseHeaders().set("x-amz-meta-direct-upload-id", metadata.get());
                        exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
                        exchange.getResponseHeaders().set("ETag", "\"final-etag\"");
                    }
                    exchange.sendResponseHeaders(completed.get() ? 200 : 404, -1);
                }
                else if (method.equals("POST") && query != null && query.contains("uploads")) {
                    assertThat(exchange.getRequestHeaders().getFirst("x-amz-checksum-algorithm"))
                        .isEqualTo(algorithm.sdkAlgorithm().toString());
                    metadata.set(exchange.getRequestHeaders().getFirst("x-amz-meta-direct-upload-id"));
                    respond(exchange, "<InitiateMultipartUploadResult><Bucket>bucket</Bucket>"
                            + "<Key>object</Key><UploadId>remote-id</UploadId></InitiateMultipartUploadResult>");
                }
                else if (method.equals("PUT")) {
                    putQuery.set(query);
                    putChecksum.set(exchange.getRequestHeaders().getFirst(checksumHeader));
                    uploaded.set(exchange.getRequestBody().readAllBytes());
                    exchange.getResponseHeaders().set("ETag", "\"part-etag\"");
                    exchange.getResponseHeaders().set(checksumHeader, checksum);
                    exchange.sendResponseHeaders(200, -1);
                }
                else if (method.equals("GET") && query != null && query.contains("uploadId")) {
                    respond(exchange, "<ListPartsResult><Bucket>bucket</Bucket><Key>object</Key>"
                            + "<UploadId>remote-id</UploadId><IsTruncated>false</IsTruncated><Part>"
                            + "<PartNumber>1</PartNumber><ETag>\"part-etag\"</ETag><Size>" + content.length + "</Size><"
                            + checksumElement + ">" + checksum + "</" + checksumElement + "></Part></ListPartsResult>");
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
        try {
            var runner = new ApplicationContextRunner()
                .withConfiguration(
                        AutoConfigurations.of(UploadAutoConfiguration.class, S3UploadAutoConfiguration.class))
                .withPropertyValues("quick.start.boot.upload.enabled=true", "quick.start.boot.upload.storage=s3",
                        "quick.start.boot.upload.workspace=" + root, "quick.start.boot.upload.s3.bucket=bucket",
                        "quick.start.boot.upload.s3.region=us-east-1",
                        "quick.start.boot.upload.s3.endpoint=http://127.0.0.1:" + server.getAddress().getPort(),
                        "quick.start.boot.upload.s3.path-style=true",
                        "quick.start.boot.upload.s3.access-key=direct-test",
                        "quick.start.boot.upload.s3.secret-key=direct-secret",
                        "quick.start.boot.upload.s3.checksum-algorithm=" + algorithm,
                        "quick.start.boot.upload.s3.direct.enabled=true");
            runner.run(context -> {
                assertThat(context).hasNotFailed();
                var ops = context.getBean(S3DirectUploadOperations.class);
                var task = ops.init("tenant", new S3DirectUploadOperations.Request("file.bin", content.length));
                assertThat(task.checksumAlgorithm()).isEqualTo(algorithm);
                var signed = ops.presignPart("tenant", task.uploadId(), 1, hash);
                var builder = HttpRequest.newBuilder(signed.url()).PUT(HttpRequest.BodyPublishers.ofByteArray(content));
                signed.headers().forEach((name, values) -> {
                    if (!name.equalsIgnoreCase("host") && !name.equalsIgnoreCase("content-length")) {
                        values.forEach(value -> builder.header(name, value));
                    }
                });
                var response = HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.discarding());
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(uploaded.get()).isEqualTo(content);
                assertThat(putQuery.get()).contains("X-Amz-Credential=direct-test", "X-Amz-Signature=");
                assertThat(putChecksum.get()).isEqualTo(checksum);
                assertThat(ops.status("tenant", task.uploadId()).uploadedParts()).hasSize(1)
                    .allSatisfy(part -> assertThat(part.checksum()).isEqualTo(checksum));
                var result = ops.complete("tenant", task.uploadId());
                assertThat(result.location().toString()).startsWith("s3://bucket/uploads/direct/");
                assertThat(completionXml.get()).contains("<" + checksumElement + ">" + checksum);
                assertThat(ops.complete("tenant", task.uploadId())).isEqualTo(result);
                try (var files = java.nio.file.Files.walk(root.resolve("direct-tasks"))) {
                    assertThat(files.filter(java.nio.file.Files::isRegularFile).map(p -> p.getFileName().toString()))
                        .containsOnly("task.lock", "task.properties", "admission.lock");
                }
            });
        }
        finally {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, String xml) throws java.io.IOException {
        byte[] body = xml.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/xml");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
    }

}
