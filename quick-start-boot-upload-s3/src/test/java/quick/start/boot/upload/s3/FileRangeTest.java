package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileRangeTest {

    @TempDir
    Path root;

    @Test
    void repeatedOpensReadOnlyTheRequestedSliceAndPreserveZeroLengthReads() throws Exception {
        Path file = Files.write(root.resolve("verified"), new byte[] { 0, 1, (byte) 255, 3, 4 });
        for (int attempt = 0; attempt < 2; attempt++) {
            try (var input = FileRange.open(file, 2, 2)) {
                assertThat(input.read(new byte[1], 0, 0)).isZero();
                assertThat(input.read()).isEqualTo(255);
                assertThat(input.readNBytes(10)).containsExactly((byte) 3);
                assertThat(input.read()).isEqualTo(-1);
                assertThat(input.read(new byte[1], 0, 0)).isZero();
            }
        }
    }

    @Test
    void truncatedOrMissingFileFailsInsteadOfSilentlyShorteningThePart() throws Exception {
        Path file = Files.write(root.resolve("verified"), new byte[] { 1 });
        try (var input = FileRange.open(file, 0, 2)) {
            assertThat(input.read()).isEqualTo(1);
            assertThatThrownBy(input::read).isInstanceOf(IOException.class).hasMessageContaining("truncated");
        }
        assertThatThrownBy(() -> FileRange.open(root.resolve("missing"), 0, 1))
            .isInstanceOf(UncheckedIOException.class);
    }

}
