package quick.start.boot.upload.s3;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import quick.start.boot.upload.UploadAutoConfiguration;
import quick.start.boot.upload.UploadOperations;
import quick.start.boot.upload.FileStorage;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import quick.start.boot.upload.UploadProperties;
import quick.start.boot.upload.UploadCleanupProperties;
import quick.start.boot.upload.UploadCleanupScheduler;
import quick.start.boot.upload.UploadScopePolicy;
import java.nio.file.Path;
import java.time.Clock;

/** 独立后端自动装配，业务始终注入 UploadOperations。 */
@AutoConfiguration(before = UploadAutoConfiguration.class)
@ConditionalOnClass(S3Client.class)
@ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "enabled", havingValue = "true")
@ConditionalOnMissingBean(UploadOperations.class)
public class S3UploadAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "storage", havingValue = "s3")
    @ConditionalOnMissingBean(FileStorage.class)
    @EnableConfigurationProperties(S3UploadProperties.class)
    static class S3StorageConfiguration {

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean
        S3Client uploadS3Client(S3UploadProperties properties) {
            return S3Clients.client(properties);
        }

        @Bean
        FileStorage s3FileStorage(S3Client client, S3UploadProperties properties) {
            return new S3FileStorage(client, properties.options());
        }

        @Configuration(proxyBeanMethods = false)
        @ConditionalOnProperty(prefix = S3DirectUploadProperties.PREFIX, name = "enabled", havingValue = "true")
        @ConditionalOnMissingBean(S3DirectUploadOperations.class)
        @EnableConfigurationProperties({ S3DirectUploadProperties.class, UploadProperties.class,
                UploadCleanupProperties.class })
        static class DirectConfiguration {

            @Bean(destroyMethod = "close")
            @ConditionalOnMissingBean
            S3Presigner uploadS3Presigner(S3Client client, S3UploadProperties properties) {
                return S3Clients.presigner(client, properties);
            }

            @Bean
            S3DirectUploadOperations s3DirectUploadOperations(S3Client client, S3Presigner presigner,
                    S3UploadProperties properties, UploadProperties uploads, S3DirectUploadProperties direct,
                    UploadScopePolicy scopes) throws java.io.IOException {
                direct.validate(uploads.idleTimeout());
                return new DefaultS3DirectUploadOperations(client, presigner,
                        new DirectUploadRepository(
                                Path.of(uploads.workspace()).resolve(DirectUploadRepository.WORKSPACE_DIRECTORY),
                                scopes),
                        properties.options(), uploads, direct, Clock.systemUTC());
            }

            @Bean
            @ConditionalOnProperty(prefix = "quick.start.boot.upload.cleanup", name = "enabled", havingValue = "true")
            UploadCleanupScheduler s3DirectUploadCleanupScheduler(S3DirectUploadOperations operations,
                    UploadCleanupProperties properties, UploadScopePolicy scopes) {
                return new UploadCleanupScheduler(operations::cleanExpired, properties, scopes);
            }

        }

    }

}
