package quick.start.boot.upload;

/** 0 表示不启用对应限制；暂存额度按分片与合并文件两份预留。 */
public record UploadResourceLimits(int maxActiveTasksPerScope, long maxStagingBytes, int maxConcurrentPublishes) {

    public UploadResourceLimits {
        if (maxActiveTasksPerScope < 0 || maxStagingBytes < 0 || maxConcurrentPublishes < 0) {
            throw new IllegalArgumentException("Upload resource limits must not be negative");
        }
    }

    public static UploadResourceLimits unlimited() {
        return new UploadResourceLimits(0, 0, 0);
    }

    public long reservation(long fileSize) {
        if (fileSize < 0) {
            throw new IllegalArgumentException("File size must not be negative");
        }
        if (maxStagingBytes == 0) {
            return 0;
        }
        if (fileSize > Long.MAX_VALUE / 2) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.STAGING_BYTES);
        }
        return Math.multiplyExact(fileSize, 2);
    }

    void check(long activeTasks, long reservedBytes, long additionalBytes) {
        if (maxActiveTasksPerScope > 0 && activeTasks >= maxActiveTasksPerScope) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.ACTIVE_TASKS);
        }
        if (maxStagingBytes > 0
                && (reservedBytes > maxStagingBytes || additionalBytes > maxStagingBytes - reservedBytes)) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.STAGING_BYTES);
        }
    }

}
