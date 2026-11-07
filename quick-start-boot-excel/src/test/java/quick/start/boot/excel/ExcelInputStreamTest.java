package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

class ExcelInputStreamTest {

    @Test
    void permitsExactLimitAndEofAcrossChunkSizes() throws Exception {
        for (int chunk : new int[] { 1, 2, 8 }) {
            var input = new ExcelInputStream(new ByteArrayInputStream(new byte[] { 1, 2, 3, 4 }), 4);
            var output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[chunk];
            for (int read; (read = input.read(buffer)) != -1;) {
                assertThat(read).isPositive();
                output.write(buffer, 0, read);
            }
            assertThat(output.toByteArray()).containsExactly(1, 2, 3, 4);
            assertThat(input.read()).isEqualTo(-1);
            assertThat(input.exceeded()).isFalse();
        }
    }

    @Test
    void boundsEachReadByRemainingBudgetAndRejectsTheNextByte() throws Exception {
        var source = new ByteArrayInputStream(new byte[6]);
        var input = new ExcelInputStream(source, 4);
        assertThat(input.read(new byte[3])).isEqualTo(3);
        assertThat(input.read(new byte[8])).isOne();
        assertThat(source.available()).isEqualTo(2);
        assertThatThrownBy(() -> input.read(new byte[8])).isInstanceOf(IOException.class);
        assertThat(input.exceeded()).isTrue();
        assertThat(input.failure()).isNull();
    }

    @Test
    void supportsSingleByteZeroLengthAndSkipWithoutClosingTheSource() throws Exception {
        var source = new ByteArrayInputStream(new byte[] { (byte) 255, 2, 3, 4 }) {
            @Override
            public void close() {
                throw new AssertionError("Source belongs to caller");
            }
        };
        var input = new ExcelInputStream(source, 3);
        assertThat(input.read(new byte[0])).isZero();
        assertThat(input.read()).isEqualTo(255);
        assertThat(input.skip(2)).isEqualTo(2);
        assertThat(input.read(new byte[0])).isZero();
        assertThatThrownBy(input::read).isInstanceOf(IOException.class);
        input.close();
    }

    @Test
    void recordsSourceFailureWithoutCallingItALimitFailure() {
        var failure = new IOException("source failed");
        var input = new ExcelInputStream(new InputStream() {
            @Override
            public int read() throws IOException {
                throw failure;
            }
        }, 10);
        assertThatThrownBy(input::read).isSameAs(failure);
        assertThat(input.failure()).isSameAs(failure);
        assertThat(input.exceeded()).isFalse();
    }

}
