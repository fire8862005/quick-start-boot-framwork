package quick.start.boot.upload.s3;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import quick.start.boot.core.upload.UploadAutoConfiguration;
import quick.start.boot.core.upload.UploadOperations;
import quick.start.boot.core.upload.UploadStorage;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

/** 独立后端自动装配，业务始终注入 UploadOperations。 */
@AutoConfiguration(before = UploadAutoConfiguration.class)
@ConditionalOnClass(S3Client.class)
@ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "enabled", havingValue = "true")
@ConditionalOnMissingBean(UploadOperations.class)
public class S3UploadAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "quick.start.boot.upload", name = "storage", havingValue = "s3")
    @ConditionalOnMissingBean(UploadStorage.class)
    @EnableConfigurationProperties(S3UploadProperties.class)
    static class S3StorageConfiguration {

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean
        S3Client uploadS3Client(S3UploadProperties properties) {
            properties.options();
            if (properties.region() == null || properties.region().isBlank()) {
                throw new IllegalArgumentException("S3 region is required unless an S3Client bean is provided");
            }
            if (properties.apiCallTimeout().isNegative() || properties.apiCallTimeout().isZero()
                    || properties.apiCallAttemptTimeout().isNegative() || properties.apiCallAttemptTimeout().isZero()
                    || properties.apiCallAttemptTimeout().compareTo(properties.apiCallTimeout()) > 0) {
                throw new IllegalArgumentException(
                        "S3 timeouts must be positive and attempt timeout must not exceed call timeout");
            }
            var builder = S3Client.builder()
                .region(Region.of(properties.region()))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(properties.pathStyle()).build())
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                    .apiCallTimeout(properties.apiCallTimeout())
                    .apiCallAttemptTimeout(properties.apiCallAttemptTimeout())
                    .build());
            if (properties.endpoint() != null) {
                builder.endpointOverride(properties.endpoint());
            }
            return builder.build();
        }

        @Bean
        UploadStorage s3UploadStorage(S3Client client, S3UploadProperties properties) {
            return new S3UploadStorage(client, properties.options());
        }

    }

}
