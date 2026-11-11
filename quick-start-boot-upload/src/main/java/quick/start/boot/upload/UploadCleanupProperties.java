package quick.start.boot.upload;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 过期任务清理调度配置；自动发现工作目录内的持久化任务。 */
@ConfigurationProperties(prefix = "quick.start.boot.upload.cleanup")
public record UploadCleanupProperties(@DefaultValue("false") boolean enabled, @DefaultValue("1h") Duration interval) {

    public UploadCleanupProperties {
        Objects.requireNonNull(interval, "interval");
        if (interval.toMillis() <= 0) {
            throw new IllegalArgumentException("Upload cleanup interval must be positive");
        }
    }

}
