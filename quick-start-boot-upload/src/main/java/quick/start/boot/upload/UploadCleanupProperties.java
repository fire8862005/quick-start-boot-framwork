package quick.start.boot.upload;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 过期任务清理调度配置；scope 由业务配置为可信租户或权限范围。 */
@ConfigurationProperties(prefix = "quick.start.boot.upload.cleanup")
public record UploadCleanupProperties(@DefaultValue("false") boolean enabled, @DefaultValue("1h") Duration interval,
        @DefaultValue List<String> scopes) {

    public UploadCleanupProperties {
        Objects.requireNonNull(interval, "interval");
        Objects.requireNonNull(scopes, "scopes");
        if (interval.toMillis() <= 0) {
            throw new IllegalArgumentException("Upload cleanup interval must be positive");
        }
        scopes = scopes.stream().map(scope -> {
            if (scope == null || scope.isBlank()) {
                throw new IllegalArgumentException("Upload cleanup scope must not be blank");
            }
            return scope;
        }).distinct().toList();
        if (enabled && scopes.isEmpty()) {
            throw new IllegalArgumentException("Upload cleanup requires at least one trusted scope");
        }
    }

}
