package quick.start.boot.upload.s3;

import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** 上传、下载共用客户端及签名配置，单独开启下载也可使用。 */
final class S3Clients {

    private S3Clients() {
    }

    static S3Client client(S3UploadProperties properties) {
        properties.options();
        if (properties.region() == null || properties.region().isBlank()) {
            throw new IllegalArgumentException("S3 region is required unless an S3Client bean is provided");
        }
        validateTimeouts(properties);
        var builder = S3Client.builder()
            .region(Region.of(properties.region()))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(properties.pathStyle()).build())
            .overrideConfiguration(ClientOverrideConfiguration.builder()
                .apiCallTimeout(properties.apiCallTimeout())
                .apiCallAttemptTimeout(properties.apiCallAttemptTimeout())
                .build());
        var credentials = properties.credentialsProvider();
        if (credentials != null) {
            builder.credentialsProvider(credentials);
        }
        if (properties.endpoint() != null) {
            builder.endpointOverride(properties.endpoint());
        }
        return builder.build();
    }

    private static void validateTimeouts(S3UploadProperties properties) {
        if (properties.apiCallTimeout().isNegative() || properties.apiCallTimeout().isZero()
                || properties.apiCallAttemptTimeout().isNegative() || properties.apiCallAttemptTimeout().isZero()
                || properties.apiCallAttemptTimeout().compareTo(properties.apiCallTimeout()) > 0) {
            throw new IllegalArgumentException(
                    "S3 timeouts must be positive and attempt timeout must not exceed call timeout");
        }
    }

    static S3Presigner presigner(S3Client client, S3UploadProperties properties) {
        var configuration = client.serviceClientConfiguration();
        var builder = S3Presigner.builder()
            .region(configuration.region())
            .credentialsProvider(configuration.credentialsProvider())
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(properties.pathStyle()).build());
        configuration.endpointOverride().ifPresent(builder::endpointOverride);
        return builder.build();
    }

}
