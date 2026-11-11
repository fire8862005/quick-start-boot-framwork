package quick.start.boot.upload;

import java.io.IOException;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/** 仅通过接口装配，存储选择由配置及独立后端 Bean 决定。 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "enabled", havingValue = "true")
@ConditionalOnMissingBean(UploadOperations.class)
@EnableConfigurationProperties({ UploadProperties.class, UploadCleanupProperties.class })
public class UploadAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    UploadOptions uploadOptions(UploadProperties properties) {
        return properties.options();
    }

    @Bean
    @ConditionalOnMissingBean(FileStorage.class)
    @ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "storage", havingValue = "file",
            matchIfMissing = true)
    FileStorage localFileStorage(UploadProperties properties, UploadOptions options) throws IOException {
        return new LocalFileStorage(Path.of(properties.workspace()).resolve("files"));
    }

    @Bean
    UploadOperations uploadOperations(UploadProperties properties, UploadOptions options, FileStorage storage)
            throws IOException {
        return new DefaultUploadOperations(Path.of(properties.workspace()).resolve("tasks"), options, storage);
    }

    @Bean
    @ConditionalOnProperty(prefix = "quick.start.boot.upload.cleanup", name = "enabled", havingValue = "true")
    UploadCleanupScheduler uploadCleanupScheduler(UploadOperations operations, UploadCleanupProperties properties) {
        return new UploadCleanupScheduler(operations::cleanExpired, properties);
    }

}
