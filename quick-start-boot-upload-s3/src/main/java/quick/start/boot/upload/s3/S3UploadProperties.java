package quick.start.boot.upload.s3;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;

/** S3 特有参数仅在选中该后端时绑定、校验。 */
@ConfigurationProperties(prefix = S3UploadProperties.PREFIX)
public record S3UploadProperties(String bucket, @DefaultValue(DEFAULT_KEY_PREFIX) String keyPrefix,
        @DefaultValue(DEFAULT_PART_SIZE) DataSize partSize, ServerSideEncryption encryption, String kmsKeyId,
        String region, URI endpoint, @DefaultValue(DEFAULT_PATH_STYLE) boolean pathStyle,
        @DefaultValue(DEFAULT_API_CALL_TIMEOUT) Duration apiCallTimeout,
        @DefaultValue(DEFAULT_API_CALL_ATTEMPT_TIMEOUT) Duration apiCallAttemptTimeout, String accessKey,
        String secretKey, String sessionToken,
        @DefaultValue(DEFAULT_CHECKSUM_ALGORITHM) S3ChecksumAlgorithm checksumAlgorithm) {

    public static final String PREFIX = "quick.start.boot.upload.s3";

    static final String DEFAULT_KEY_PREFIX = "uploads";

    static final String DEFAULT_PART_SIZE = "8MB";

    static final String DEFAULT_CHECKSUM_ALGORITHM = "SHA256";

    private static final String DEFAULT_PATH_STYLE = "false";

    private static final String DEFAULT_API_CALL_TIMEOUT = "5m";

    private static final String DEFAULT_API_CALL_ATTEMPT_TIMEOUT = "2m";

    AwsCredentialsProvider credentialsProvider() {
        boolean access = accessKey != null && !accessKey.isBlank();
        boolean secret = secretKey != null && !secretKey.isBlank();
        boolean token = sessionToken != null && !sessionToken.isBlank();
        if (access != secret || (token && !access)) {
            throw new IllegalArgumentException(
                    "S3 access-key and secret-key must be configured together; session-token requires both");
        }
        if (!access) {
            // 不覆盖 SDK 自己管理的默认凭据链及其生命周期。
            return null;
        }
        return StaticCredentialsProvider.create(token ? AwsSessionCredentials.create(accessKey, secretKey, sessionToken)
                : AwsBasicCredentials.create(accessKey, secretKey));
    }

    @Override
    public String toString() {
        return "S3UploadProperties[bucket=" + bucket + ", region=" + region + ", credentials=[REDACTED]]";
    }

    S3UploadOptions options() {
        return new S3UploadOptions(bucket, keyPrefix, partSize.toBytes(), encryption, kmsKeyId, checksumAlgorithm);
    }

}
