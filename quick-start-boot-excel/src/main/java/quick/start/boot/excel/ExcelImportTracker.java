package quick.start.boot.excel;

import java.util.ArrayList;
import java.util.List;

/** 一个工作簿内所有 Sheet 共享的行数、错误明细和处理中止状态。 */
final class ExcelImportTracker {

    private final ExcelProperties limits;

    private final List<ExcelError> errors = new ArrayList<>();

    private long total;

    private long processed;

    private long rejected;

    private long errorCount;

    private ExcelImportException failure;

    ExcelImportTracker(ExcelProperties limits) {
        this.limits = limits;
    }

    void countRow() {
        if (total == limits.maxImportRows()) {
            throw abort(ExcelImportException.Reason.LIMIT,
                    "Excel 导入行数超过上限（max-import-rows=" + limits.maxImportRows() + "），请拆分文件后重试", null);
        }
        total++;
    }

    void reject() {
        rejected++;
    }

    void processed(int count) {
        processed += count;
    }

    void addError(ExcelError error) {
        errorCount++;
        if (errors.size() < limits.maxErrors()) {
            errors.add(error);
        }
    }

    ExcelImportException failure() {
        return failure;
    }

    ExcelImportException abort(ExcelImportException.Reason reason, String message, Throwable cause) {
        failure = new ExcelImportException(reason, message, result(), cause);
        return failure;
    }

    ExcelImportResult result() {
        return new ExcelImportResult(total, processed, rejected, errorCount, errors);
    }

}
