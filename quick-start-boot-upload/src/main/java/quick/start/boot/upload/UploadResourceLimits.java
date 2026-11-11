package quick.start.boot.upload;

/** 上传资源限制；暂存额度按分片与合并文件两份预留。 */
public record UploadResourceLimits(int maxActiveTasksPerScope, long maxStagingBytes, int maxConcurrentPublishes) {

    public static final int DEFAULT_MAX_ACTIVE_TASKS_PER_SCOPE = 4;

    public static final long DEFAULT_MAX_STAGING_BYTES = 40L * 1024 * 1024 * 1024;

    public static final int DEFAULT_MAX_CONCURRENT_PUBLISHES = 2;

    public UploadResourceLimits {
        if (maxActiveTasksPerScope <= 0 || maxStagingBytes <= 0 || maxConcurrentPublishes <= 0) {
            throw new IllegalArgumentException("Upload resource limits must be positive");
        }
    }

    public static UploadResourceLimits defaults() {
        return new UploadResourceLimits(DEFAULT_MAX_ACTIVE_TASKS_PER_SCOPE, DEFAULT_MAX_STAGING_BYTES,
                DEFAULT_MAX_CONCURRENT_PUBLISHES);
    }

    public long reservation(long fileSize) {
        if (fileSize < 0) {
            throw new IllegalArgumentException("File size must not be negative");
        }
        if (fileSize > Long.MAX_VALUE / 2) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.STAGING_BYTES);
        }
        return Math.multiplyExact(fileSize, 2);
    }

    void check(long activeTasks, long reservedBytes, long additionalBytes) {
        if (activeTasks >= maxActiveTasksPerScope) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.ACTIVE_TASKS);
        }
        if (reservedBytes > maxStagingBytes || additionalBytes > maxStagingBytes - reservedBytes) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.STAGING_BYTES);
        }
    }

}
