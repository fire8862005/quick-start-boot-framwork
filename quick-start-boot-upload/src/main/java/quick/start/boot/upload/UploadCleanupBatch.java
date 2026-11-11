package quick.start.boot.upload;

import java.io.IOException;

/** 遍历任务时隔离单任务 I/O 故障；保留全部失败原因供调度器记录并重试。 */
public final class UploadCleanupBatch {

    private UploadCleanupBatch() {
    }

    public static <T> int clean(Iterable<T> ids, TaskCleanup<T> cleanup) throws IOException {
        int removed = 0;
        IOException failure = null;
        for (T id : ids) {
            try {
                removed += cleanup.clean(id);
            }
            catch (IOException ex) {
                if (failure == null) {
                    failure = new IOException("Some expired upload tasks could not be cleaned; retained for retry");
                }
                failure.addSuppressed(ex);
            }
        }
        if (failure != null) {
            throw failure;
        }
        return removed;
    }

    @FunctionalInterface
    public interface TaskCleanup<T> {

        int clean(T id) throws IOException;

    }

}
