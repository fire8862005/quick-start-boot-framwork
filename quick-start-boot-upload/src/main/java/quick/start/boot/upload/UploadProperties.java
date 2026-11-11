package quick.start.boot.upload;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/** Spring Boot 外部配置；关闭时不创建上传目录或存储客户端。 */
@ConfigurationProperties(prefix = "quick.start.boot.upload")
public record UploadProperties(@DefaultValue("false") boolean enabled, @DefaultValue("file") String storage,
        @DefaultValue("./runtime/uploads") String workspace, @DefaultValue("20GB") DataSize maxFileSize,
        @DefaultValue("8MB") DataSize maxChunkSize, @DefaultValue("100000") int maxChunks,
        @DefaultValue("64KB") DataSize bufferSize, @DefaultValue("255") int maxFileNameLength,
        @DefaultValue("24h") Duration idleTimeout, @DefaultValue Resources resources) {

    @org.springframework.boot.context.properties.bind.ConstructorBinding
    public UploadProperties {
        java.util.Objects.requireNonNull(resources, "resources");
    }

    public UploadProperties(boolean enabled, String storage, String workspace, DataSize maxFileSize,
            DataSize maxChunkSize, int maxChunks, DataSize bufferSize, int maxFileNameLength, Duration idleTimeout) {
        this(enabled, storage, workspace, maxFileSize, maxChunkSize, maxChunks, bufferSize, maxFileNameLength,
                idleTimeout, new Resources(0, DataSize.ofBytes(0), 0));
    }

    public record Resources(@DefaultValue("0") int maxActiveTasksPerScope, @DefaultValue("0B") DataSize maxStagingSize,
            @DefaultValue("0") int maxConcurrentPublishes) {

        public Resources {
            new UploadResourceLimits(maxActiveTasksPerScope,
                    java.util.Objects.requireNonNull(maxStagingSize, "maxStagingSize").toBytes(),
                    maxConcurrentPublishes);
        }

        public UploadResourceLimits limits() {
            return new UploadResourceLimits(maxActiveTasksPerScope, maxStagingSize.toBytes(), maxConcurrentPublishes);
        }

    }

    UploadOptions options() {
        if (workspace == null || workspace.isBlank()) {
            throw new IllegalArgumentException("Upload workspace must not be blank");
        }
        return new UploadOptions(maxFileSize.toBytes(), maxChunkSize.toBytes(), maxChunks,
                Math.toIntExact(bufferSize.toBytes()), maxFileNameLength, idleTimeout, resources.limits());
    }

}
