package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class UploadResourceLimitsValueTest {

    @Test
    void negativeLimitsAndSizesAreRejected() {
        assertThatThrownBy(() -> new UploadResourceLimits(-1, 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadResourceLimits(1, -1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadResourceLimits(1, 1, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadResourceLimits(0, 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadResourceLimits(1, 0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadResourceLimits(1, 1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadResourceLimits(1, 1, 1).reservation(-1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new UploadResourceLimits(1, 1, 1).reservation(0)).isZero();
    }

    @Test
    void exactCapacityIsAllowedButNextTaskOrByteIsRejected() {
        var limits = new UploadResourceLimits(2, 10, 1);
        assertThat(limits.reservation(5)).isEqualTo(10);
        assertThatCode(() -> limits.check(1, 6, 4)).doesNotThrowAnyException();
        assertThatCode(() -> limits.check(1, 10, 0)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limits.check(2, 0, 0)).isInstanceOf(UploadLimitExceededException.class);
        assertThatThrownBy(() -> limits.check(1, 10, 1)).isInstanceOf(UploadLimitExceededException.class);
        assertThatThrownBy(() -> limits.check(2, 0, 0)).isInstanceOf(UploadLimitExceededException.class)
            .extracting(error -> ((UploadLimitExceededException) error).limit())
            .isEqualTo(UploadLimitExceededException.Limit.ACTIVE_TASKS);
        assertThatThrownBy(() -> limits.check(1, 6, 5)).isInstanceOf(UploadLimitExceededException.class)
            .extracting(error -> ((UploadLimitExceededException) error).limit())
            .isEqualTo(UploadLimitExceededException.Limit.STAGING_BYTES);
        assertThatThrownBy(() -> limits.check(0, 11, 0)).isInstanceOf(UploadLimitExceededException.class);
    }

    @Test
    void defaultsAndReservationArithmeticAreSafe() {
        assertThat(UploadResourceLimits.defaults()).isEqualTo(new UploadResourceLimits(4, 40L * 1024 * 1024 * 1024, 2));
        var limits = new UploadResourceLimits(1, Long.MAX_VALUE, 1);
        assertThat(limits.reservation(Long.MAX_VALUE / 2)).isEqualTo(Long.MAX_VALUE - 1);
        assertThatThrownBy(() -> limits.reservation(Long.MAX_VALUE / 2 + 1))
            .isInstanceOf(UploadLimitExceededException.class);
        assertThatCode(() -> limits.check(0, Long.MAX_VALUE - 1, 1)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limits.check(0, Long.MAX_VALUE - 1, 2))
            .isInstanceOf(UploadLimitExceededException.class);
    }

}
