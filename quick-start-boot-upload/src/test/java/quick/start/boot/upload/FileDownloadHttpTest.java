package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

class FileDownloadHttpTest {

    @TempDir
    Path root;

    @Test
    void clientResumesUsingHttpMetadataAndReceivesHeadAnd416() throws Exception {
        byte[] bytes = "0123456789".getBytes(StandardCharsets.UTF_8);
        var storage = new LocalFileStorage(root.resolve("files"));
        var file = storage.store("a".repeat(64) + "/" + "b".repeat(64), Files.write(root.resolve("source"), bytes),
                bytes.length, UploadHashes.sha256(new ByteArrayInputStream(bytes)), "text/plain", "file.bin");
        var downloads = new DefaultDownloadOperations(new LocalFileStorage(root.resolve("files")));
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/file", exchange -> {
            try {
                var headers = new HttpHeaders();
                exchange.getRequestHeaders().forEach(headers::put);
                var response = downloads.prepare(new DownloadRequest(file, "file.txt"),
                        HttpMethod.valueOf(exchange.getRequestMethod()), headers);
                response.headers().forEach((name, values) -> exchange.getResponseHeaders().put(name, values));
                long count = response.headers().getContentLength();
                exchange.sendResponseHeaders(response.statusCode(),
                        exchange.getRequestMethod().equals("HEAD") || count == 0 ? -1 : count);
                response.writeTo(exchange.getResponseBody());
            }
            finally {
                exchange.close();
            }
        });
        server.start();
        try {
            var client = HttpClient.newHttpClient();
            URI url = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/file");
            var full = client.send(HttpRequest.newBuilder(url).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(full.statusCode()).isEqualTo(200);
            assertThat(full.body()).isEqualTo("0123456789");
            var resumed = client.send(HttpRequest.newBuilder(url)
                .header("Range", "bytes=4-")
                .header("If-Range", full.headers().firstValue("ETag").orElseThrow())
                .GET()
                .build(), HttpResponse.BodyHandlers.ofString());
            assertThat(resumed.statusCode()).isEqualTo(206);
            assertThat(resumed.body()).isEqualTo("456789");
            assertThat(resumed.headers().firstValue("Content-Range")).contains("bytes 4-9/10");
            var head = client.send(
                    HttpRequest.newBuilder(url).method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(head.statusCode()).isEqualTo(200);
            assertThat(head.body()).isEmpty();
            assertThat(head.headers().firstValue("Content-Length")).contains("10");
            var invalid = client.send(HttpRequest.newBuilder(url).header("Range", "bytes=10-").GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(invalid.statusCode()).isEqualTo(416);
            assertThat(invalid.headers().firstValue("Content-Range")).contains("bytes */10");
        }
        finally {
            server.stop(0);
        }
    }

}
