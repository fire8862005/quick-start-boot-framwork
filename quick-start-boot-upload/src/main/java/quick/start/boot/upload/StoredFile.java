package quick.start.boot.upload;

import java.net.URI;
import java.util.Objects;

/** 完成文件记录，绑定文件名、内容校验值及存储表示；location 仅供服务端使用。 */
public record StoredFile(URI location, String fileName, String sha256, FileMetadata metadata) {
    public StoredFile {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(metadata, "metadata");
        validateFileName(fileName);
        if (sha256 != null && !sha256.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid SHA-256");
        }
    }

    public long fileSize() {
        return metadata.fileSize();
    }

    public String contentType() {
        return metadata.contentType();
    }

    public String versionId() {
        return metadata.versionId();
    }

    public static void validateFileName(String fileName) {
        if (fileName == null || fileName.isBlank()
                || fileName.chars().anyMatch(c -> Character.isISOControl(c) || c == '/' || c == '\\')) {
            throw new IllegalArgumentException("Invalid file name");
        }
    }
}
