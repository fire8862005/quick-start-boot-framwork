package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FileMetadataTest {

    @Test
    void acceptsExactRangesAndRejectsNegativeOrOverflowingBounds() {
        var metadata = new FileMetadata(3, "text/plain", "\"tag\"", null, null);
        for (long[] range : new long[][] { { 0, 3 }, { 2, 1 }, { 3, 0 } }) {
            assertThatCode(() -> metadata.validateRange(range[0], range[1])).doesNotThrowAnyException();
        }
        for (long[] range : new long[][] { { -1, 0 }, { 0, -1 }, { 4, 0 }, { 2, 2 }, { 0, 4 }, { 2, Long.MAX_VALUE },
                { Long.MAX_VALUE, Long.MAX_VALUE } }) {
            assertThatThrownBy(() -> metadata.validateRange(range[0], range[1]))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

}
