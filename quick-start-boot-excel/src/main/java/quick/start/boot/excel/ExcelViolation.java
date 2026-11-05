package quick.start.boot.excel;

import java.util.Objects;

/** 业务主动返回的行校验错误；field 可以为空，message 应适合向使用者展示。 */
public record ExcelViolation(String field, String message) {
    public ExcelViolation {
        Objects.requireNonNull(message, "message");
    }
}
