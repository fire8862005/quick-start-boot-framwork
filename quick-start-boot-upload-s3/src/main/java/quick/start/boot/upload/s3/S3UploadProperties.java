package quick.start.boot.upload.s3;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

/** S3 特有参数仅在选中该后端时绑定、校验。 */
@ConfigurationProperties(prefix = "quick.start.boot.upload.s3")
public record S3UploadProperties(String bucket, @DefaultValue("uploads") String keyPrefix,
        @DefaultValue("8MB") DataSize partSize, ServerSideEncryption encryption, String kmsKeyId, String region,
        URI endpoint, @DefaultValue("false") boolean pathStyle, @DefaultValue("5m") Duration apiCallTimeout,
        @DefaultValue("2m") Duration apiCallAttemptTimeout) {

    S3UploadOptions options() {
        return new S3UploadOptions(bucket, keyPrefix, partSize.toBytes(), encryption, kmsKeyId);
    }

}
