package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class DownloadPropertiesTest {

    @Test
    void signatureDurationIncludesEndpointsAndRejectsOutOfRangeValues() {
        for (Duration duration : new Duration[] { Duration.ofSeconds(1), Duration.ofMinutes(15), Duration.ofDays(7) }) {
            assertThatCode(() -> new DownloadProperties(true, duration).validateSignatureDuration())
                .doesNotThrowAnyException();
        }
        for (Duration duration : new Duration[] { null, Duration.ZERO, Duration.ofSeconds(-1),
                Duration.ofSeconds(1).minusNanos(1), Duration.ofDays(7).plusNanos(1) }) {
            assertThatThrownBy(() -> new DownloadProperties(true, duration).validateSignatureDuration())
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

}
