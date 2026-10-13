package quick.start.boot.upload;

import java.io.IOException;
import java.io.OutputStream;
import org.springframework.http.HttpHeaders;

/** 响应体按需流式写出；不关闭业务提供的输出流，HEAD 和错误响应不打开文件。 */
public record DownloadResponse(int statusCode, HttpHeaders headers, Body body) {
    public DownloadResponse {
        HttpHeaders copy = new HttpHeaders();
        headers.forEach((name, values) -> copy.put(name, java.util.List.copyOf(values)));
        headers = HttpHeaders.readOnlyHttpHeaders(copy);
        java.util.Objects.requireNonNull(body, "body");
    }

    public void writeTo(OutputStream output) throws IOException {
        body.writeTo(output);
    }

    @FunctionalInterface
    public interface Body {

        void writeTo(OutputStream output) throws IOException;

    }
}
