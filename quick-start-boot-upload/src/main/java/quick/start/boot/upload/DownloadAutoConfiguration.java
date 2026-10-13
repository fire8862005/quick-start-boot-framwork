package quick.start.boot.upload;

import java.nio.file.Path;
import java.io.IOException;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = UploadAutoConfiguration.class,
        afterName = "quick.start.boot.upload.s3.S3DownloadAutoConfiguration")
@ConditionalOnProperty(prefix = "quick.start.boot.download", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(UploadProperties.class)
@ConditionalOnMissingBean(DownloadOperations.class)
public class DownloadAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(FileStorage.class)
    @ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "storage", havingValue = "file",
            matchIfMissing = true)
    FileStorage downloadFileStorage(UploadProperties properties) throws IOException {
        if (properties.workspace() == null || properties.workspace().isBlank()) {
            throw new IllegalArgumentException("Download workspace must not be blank");
        }
        return new LocalFileStorage(Path.of(properties.workspace()).resolve("files"));
    }

    @Bean
    DownloadOperations downloadOperations(FileStorage storage) {
        return new DefaultDownloadOperations(storage);
    }

}
