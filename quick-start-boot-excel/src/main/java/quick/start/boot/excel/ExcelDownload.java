package quick.start.boot.excel;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/** 可选 Spring Web 辅助，不暴露 Controller，不为动态生成内容声明 Range 或文件长度。 */
public final class ExcelDownload {

    public static final String CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private ExcelDownload() {
    }

    public static HttpHeaders headers(String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.chars().anyMatch(Character::isISOControl)
                || fileName.contains("/") || fileName.contains("\\")) {
            throw new IllegalArgumentException("Invalid Excel download filename");
        }
        String name = fileName.toLowerCase(Locale.ROOT).endsWith(".xlsx") ? fileName : fileName + ".xlsx";
        if (name.length() > 255) {
            throw new IllegalArgumentException("Excel download filename is too long");
        }
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(CONTENT_TYPE));
        headers.setContentDisposition(ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build());
        headers.setCacheControl("private, no-store");
        return HttpHeaders.readOnlyHttpHeaders(headers);
    }

}
