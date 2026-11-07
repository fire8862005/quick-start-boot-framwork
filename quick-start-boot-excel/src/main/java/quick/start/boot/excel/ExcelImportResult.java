package quick.start.boot.excel;

import java.util.List;

/**
 * processedRows 只统计处理回调正常返回的行，不等同于数据库已提交。正常返回可包含拒绝行；异常携带的结果仅为中止时快照，
 * 不代表整文件成功、失败批次无副作用或已处理批次已回滚。
 */
public record ExcelImportResult(long totalRows, long processedRows, long rejectedRows, long errorCount,
        List<ExcelError> errors) {

    public ExcelImportResult {
        errors = List.copyOf(errors);
        if (totalRows < 0 || processedRows < 0 || rejectedRows < 0 || errorCount < 0) {
            throw new IllegalArgumentException("Import statistics must be nonnegative");
        }
        if (processedRows > totalRows || rejectedRows > totalRows - processedRows || errors.size() > errorCount) {
            throw new IllegalArgumentException("Inconsistent import statistics");
        }
    }

    public boolean errorsTruncated() {
        return errorCount > errors.size();
    }

    /** 中止时尚未确认处理成功的行，可能包含回调失败的整个批次。 */
    public long pendingRows() {
        return totalRows - processedRows - rejectedRows;
    }
}
