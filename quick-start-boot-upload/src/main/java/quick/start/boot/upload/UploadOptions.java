package quick.start.boot.upload;

import java.time.Duration;
import java.util.Objects;

/** 上传资源边界；不可变配置可安全用于多个请求。 */
public record UploadOptions(long maxFileSize, long maxChunkSize, int maxChunks, int bufferSize, int maxFileNameLength,
        Duration idleTimeout, UploadResourceLimits resources) {

    public UploadOptions {
        Objects.requireNonNull(idleTimeout, "idleTimeout");
        Objects.requireNonNull(resources, "resources");
        if (maxFileSize <= 0 || maxChunkSize <= 0 || maxChunks <= 0 || bufferSize <= 0 || maxFileNameLength <= 0
                || idleTimeout.isZero() || idleTimeout.isNegative()) {
            throw new IllegalArgumentException("Upload limits and timeout must be positive");
        }
    }

    public UploadOptions(long maxFileSize, long maxChunkSize, int maxChunks, int bufferSize, int maxFileNameLength,
            Duration idleTimeout) {
        this(maxFileSize, maxChunkSize, maxChunks, bufferSize, maxFileNameLength, idleTimeout,
                UploadResourceLimits.unlimited());
    }

    public static UploadOptions defaults() {
        return new UploadOptions(20L * 1024 * 1024 * 1024, 8L * 1024 * 1024, 100_000, 64 * 1024, 255,
                Duration.ofHours(24));
    }

}
