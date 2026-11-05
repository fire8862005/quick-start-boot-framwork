package quick.start.boot.excel;

/** 导入中止。result 只反映已扫描部分；异常及统计均不代表数据库事务已回滚或提交。 */
public class ExcelImportException extends RuntimeException {

    private final Reason reason;

    private final ExcelImportResult result;

    public ExcelImportException(Reason reason, String message, ExcelImportResult result, Throwable cause) {
        super(message, cause);
        this.reason = reason;
        this.result = result;
    }

    public Reason reason() {
        return reason;
    }

    public ExcelImportResult result() {
        return result;
    }

    public enum Reason {

        FORMAT, LIMIT, PROCESSING,

        /** FAIL_FAST 策略遇到行错误；错误位置和分类见 result。 */
        ROW_ERROR

    }

}
