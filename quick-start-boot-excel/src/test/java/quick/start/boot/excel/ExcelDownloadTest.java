package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class ExcelDownloadTest {

    @Test
    void createsChineseFilenameHeadersWithoutClaimingRangeSupport() {
        var headers = ExcelDownload.headers("用户清单");
        assertThat(headers.getContentDisposition().getFilename()).isEqualTo("用户清单.xlsx");
        assertThat(headers.getContentType().toString()).isEqualTo(ExcelDownload.CONTENT_TYPE);
        assertThat(headers.getCacheControl()).isEqualTo("private, no-store");
        assertThat(headers).doesNotContainKeys(HttpHeaders.CONTENT_LENGTH, HttpHeaders.ACCEPT_RANGES);
        assertThat(ExcelDownload.headers("Users.XLSX").getContentDisposition().getFilename()).isEqualTo("Users.XLSX");
        assertThatThrownBy(() -> headers.clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void allowsExactly255CharactersIncludingTheExtension() {
        String name = "a".repeat(250) + ".xlsx";
        assertThat(ExcelDownload.headers(name).getContentDisposition().getFilename()).isEqualTo(name);
        assertThatThrownBy(() -> ExcelDownload.headers("a" + name)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ExcelDownload.headers("a".repeat(250)).getContentDisposition().getFilename()).isEqualTo(name);
    }

    @Test
    void rejectsHeaderInjectionAndPathFilenames() {
        for (String name : new String[] { "a\r\nb", "../a", "a\\b", " ", "a".repeat(256) }) {
            assertThatThrownBy(() -> ExcelDownload.headers(name)).isInstanceOf(IllegalArgumentException.class);
        }
    }

}
