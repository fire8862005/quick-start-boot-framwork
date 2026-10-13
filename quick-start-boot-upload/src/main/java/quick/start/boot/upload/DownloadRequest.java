package quick.start.boot.upload;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.springframework.http.ContentDisposition;

/** file 必须来自业务鉴权后查询的完成文件记录，禁止直接使用客户端传入的存储位置。 */
public record DownloadRequest(StoredFile file, String fileName) {
    public DownloadRequest {
        Objects.requireNonNull(file, "file");
        StoredFile.validateFileName(fileName);
    }

    public DownloadRequest(StoredFile file) {
        this(file, file.fileName());
    }

    public String contentDisposition() {
        return ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString();
    }
}
