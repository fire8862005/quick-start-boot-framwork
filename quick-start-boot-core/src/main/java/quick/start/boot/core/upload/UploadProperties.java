package quick.start.boot.core.upload;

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
        @DefaultValue("24h") Duration idleTimeout) {

    UploadOptions options() {
        if (workspace == null || workspace.isBlank()) {
            throw new IllegalArgumentException("Upload workspace must not be blank");
        }
        return new UploadOptions(maxFileSize.toBytes(), maxChunkSize.toBytes(), maxChunks,
                Math.toIntExact(bufferSize.toBytes()), maxFileNameLength, idleTimeout);
    }

}
