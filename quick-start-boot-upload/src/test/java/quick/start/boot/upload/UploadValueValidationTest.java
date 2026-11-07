package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class UploadValueValidationTest {

    @Test
    void acceptsExactContentTypeLengthAndRejectsLongerValues() {
        String exact = "application/" + "a".repeat(244);
        assertThat(exact).hasSize(256);
        assertThat(UploadContentTypes.normalize(exact)).isEqualTo(exact);
        assertThatThrownBy(() -> UploadContentTypes.normalize(exact + "a")).isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid upload content type");
        for (String invalid : new String[] { "", " ", "text/plain\r\n" }) {
            assertThatThrownBy(() -> UploadContentTypes.normalize(invalid)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid upload content type");
        }
    }

    @Test
    void rejectsMissingAndBlankFileNamesWithThePublicValidationError() {
        for (String name : new String[] { null, "", " " }) {
            assertThatThrownBy(() -> StoredFile.validateFileName(name)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid file name");
        }
    }

}
