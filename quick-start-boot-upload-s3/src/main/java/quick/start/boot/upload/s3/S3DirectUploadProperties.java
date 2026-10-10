package quick.start.boot.upload.s3;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 直传默认关闭；签名有效期不能超过任务闲置期限。 */
@ConfigurationProperties(prefix = S3DirectUploadProperties.PREFIX)
public record S3DirectUploadProperties(@DefaultValue(DEFAULT_ENABLED) boolean enabled,
        @DefaultValue(DEFAULT_SIGNATURE_DURATION) Duration signatureDuration) {

    public static final String PREFIX = S3UploadProperties.PREFIX + ".direct";

    static final String DEFAULT_ENABLED = "false";

    static final String DEFAULT_SIGNATURE_DURATION = "15m";

    private static final Duration MAX_SIGNATURE_DURATION = Duration.ofDays(7);

    void validate(Duration idleTimeout) {
        if (signatureDuration == null || signatureDuration.isNegative() || signatureDuration.isZero()
                || signatureDuration.compareTo(MAX_SIGNATURE_DURATION) > 0
                || signatureDuration.compareTo(idleTimeout) > 0) {
            throw new IllegalArgumentException(
                    "Direct signature duration must be positive, at most 7 days and no longer than idle-timeout");
        }
    }
}
