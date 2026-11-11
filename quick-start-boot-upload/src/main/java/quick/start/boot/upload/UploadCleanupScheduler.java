package quick.start.boot.upload;

import java.io.IOException;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 周期发现并清理过期任务，失败记录保留到下一周期重试。 */
public final class UploadCleanupScheduler {

    private static final Logger LOG = Logger.getLogger(UploadCleanupScheduler.class.getName());

    private final Cleanup operation;

    public UploadCleanupScheduler(Cleanup operation) {
        this.operation = java.util.Objects.requireNonNull(operation, "operation");
    }

    @Scheduled(fixedDelayString = "${quick.start.boot.upload.cleanup.interval:1h}",
            scheduler = "uploadCleanupTaskScheduler")
    public void runCleanup() {
        try {
            operation.clean();
        }
        catch (IOException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Failed to clean some expired uploads; retained for retry", ex);
        }
    }

    @FunctionalInterface
    public interface Cleanup {

        int clean() throws IOException;

    }

}
