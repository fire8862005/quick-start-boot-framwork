package quick.start.boot.upload;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 下载独立开启；signatureDuration 仅用于 S3 下载授权。 */
@ConfigurationProperties(prefix = "quick.start.boot.download")
public record DownloadProperties(@DefaultValue("false") boolean enabled,
        @DefaultValue("15m") Duration signatureDuration) {
    public void validateSignatureDuration() {
        if (signatureDuration == null || signatureDuration.compareTo(Duration.ofSeconds(1)) < 0
                || signatureDuration.compareTo(Duration.ofDays(7)) > 0) {
            throw new IllegalArgumentException("Download signature duration must be between 1 second and 7 days");
        }
    }
}
