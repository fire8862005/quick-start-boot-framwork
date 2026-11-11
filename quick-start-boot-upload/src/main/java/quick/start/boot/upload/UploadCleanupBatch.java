package quick.start.boot.upload;

import java.io.IOException;

/** 遍历任务时隔离单任务 I/O 故障；保留全部失败原因供调度器记录并重试。 */
public final class UploadCleanupBatch {

    private UploadCleanupBatch() {
    }

    public static int clean(Iterable<String> ids, TaskCleanup cleanup) throws IOException {
        int removed = 0;
        IOException failure = null;
        for (String id : ids) {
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
    public interface TaskCleanup {

        int clean(String id) throws IOException;

    }

}
