package quick.start.boot.upload;

import java.time.Instant;

/** 存储查询得到的表示快照；ETag 用于版本校验，不能等同于内容 SHA-256。 */
public record FileMetadata(long fileSize, String contentType, String eTag, Instant lastModified, String versionId) {
    public FileMetadata {
        if (fileSize < 0 || eTag == null || !eTag.matches("\"[\\x21\\x23-\\x7E\\x80-\\xFF]*\"")) {
            throw new IllegalArgumentException("Invalid file representation metadata");
        }
        contentType = UploadContentTypes.normalize(contentType);
        if ("null".equals(versionId)) {
            versionId = null;
        }
        if (versionId != null && (versionId.isBlank() || versionId.chars().anyMatch(Character::isISOControl))) {
            throw new IllegalArgumentException("Invalid object version");
        }
    }

    public void validateRange(long offset, long length) {
        if (offset < 0 || length < 0 || offset > fileSize || length > fileSize - offset) {
            throw new IllegalArgumentException("Read range exceeds file size");
        }
    }
}
