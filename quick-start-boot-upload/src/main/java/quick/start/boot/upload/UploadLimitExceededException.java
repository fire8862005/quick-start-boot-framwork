package quick.start.boot.upload;

/** 容量不足时拒绝本次操作；业务层可映射为限流响应并提示稍后重试。 */
public final class UploadLimitExceededException extends IllegalStateException {

    public enum Limit {

        ACTIVE_TASKS, STAGING_BYTES, CONCURRENT_PUBLISHES, ADMISSION_BUSY

    }

    private final Limit limit;

    public UploadLimitExceededException(Limit limit) {
        super("Upload resource limit exceeded: " + limit);
        this.limit = java.util.Objects.requireNonNull(limit, "limit");
    }

    public Limit limit() {
        return limit;
    }

}
