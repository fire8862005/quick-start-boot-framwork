package quick.start.boot.core.upload;

import java.net.URI;
import java.util.Objects;

/** 各存储后端统一的完成结果，location 仅供服务端使用。 */
public record UploadedFile(URI location, long fileSize, String sha256) {
    public UploadedFile {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(sha256, "sha256");
        if (fileSize < 0) {
            throw new IllegalArgumentException("fileSize must not be negative");
        }
    }
}
