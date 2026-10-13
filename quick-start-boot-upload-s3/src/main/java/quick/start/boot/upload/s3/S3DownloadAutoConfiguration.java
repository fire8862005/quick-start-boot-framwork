package quick.start.boot.upload.s3;

import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import quick.start.boot.upload.DownloadProperties;
import quick.start.boot.upload.FileStorage;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@AutoConfiguration(after = S3UploadAutoConfiguration.class)
@ConditionalOnClass(S3Client.class)
@ConditionalOnExpression("${quick.start.boot.download.enabled:false}")
@ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "storage", havingValue = "s3")
@EnableConfigurationProperties({ S3UploadProperties.class, DownloadProperties.class })
public class S3DownloadAutoConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(S3Client.class)
    S3Client downloadS3Client(S3UploadProperties properties) {
        return S3Clients.client(properties);
    }

    @Bean
    @ConditionalOnMissingBean(FileStorage.class)
    FileStorage downloadS3Storage(S3Client client, S3UploadProperties properties) {
        return new S3FileStorage(client, properties.options());
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingBean(S3DownloadOperations.class)
    static class PresignedConfiguration {

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean(S3Presigner.class)
        S3Presigner downloadS3Presigner(S3Client client, S3UploadProperties properties) {
            return S3Clients.presigner(client, properties);
        }

        @Bean
        S3DownloadOperations s3DownloadOperations(S3Presigner presigner, S3UploadProperties properties,
                DownloadProperties downloads, FileStorage storage) {
            return new DefaultS3DownloadOperations(storage, presigner, properties.options(), downloads,
                    Clock.systemUTC());
        }

    }

}
