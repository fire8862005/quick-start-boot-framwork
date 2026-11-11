package quick.start.boot.upload;

import java.io.IOException;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 按配置的可信 scope 周期清理过期任务，单个 scope 失败不影响其他 scope。 */
public final class UploadCleanupScheduler {

    private static final Logger LOG = Logger.getLogger(UploadCleanupScheduler.class.getName());

    private final Cleanup operation;

    private final UploadCleanupProperties properties;

    public UploadCleanupScheduler(Cleanup operation, UploadCleanupProperties properties, UploadScopePolicy scopes) {
        this.operation = java.util.Objects.requireNonNull(operation, "operation");
        this.properties = properties;
        properties.scopes().forEach(scope -> {
            UploadScopePolicy.requireValid(scope);
            scopes.check(scope);
        });
    }

    @Scheduled(fixedDelayString = "${quick.start.boot.upload.cleanup.interval:1h}",
            scheduler = "uploadCleanupTaskScheduler")
    public void runCleanup() {
        for (String scope : properties.scopes()) {
            try {
                operation.clean(scope);
            }
            catch (IOException | RuntimeException ex) {
                LOG.log(Level.WARNING, "Failed to clean expired uploads for scope " + scope, ex);
            }
        }
    }

    @FunctionalInterface
    public interface Cleanup {

        int clean(String scope) throws IOException;

    }

}
