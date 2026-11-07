package quick.start.boot.excel;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.function.Consumer;

/**
 * XLSX 统一处理入口，支持 Fesod 原生 Converter 和 WriteHandler。调用方负责关闭输入输出流。 完整原生流程直接使用随组件传递引入的
 * FesodSheet，不经组件工厂转发。
 */
public interface ExcelOperations {

    default <T> ExcelImportResult read(InputStream input, Class<T> rowType, Consumer<List<T>> batchHandler) {
        return read(input, ExcelImport.of(rowType), batchHandler);
    }

    /**
     * 转换、字段和业务校验失败的行不会交给 handler，按 specification 的行错误策略继续或中止。
     * 结构、资源和处理异常始终中止，不自动重试或回滚；统计仅表示已扫描和回调正常返回的行。
     */
    <T> ExcelImportResult read(InputStream input, ExcelImport<T> specification, Consumer<List<T>> batchHandler);

    /**
     * 一次读取多个指定 Sheet；返回值为整个工作簿的聚合统计，各 Sheet 共用文件、行数和错误明细上限。 默认实现兼容一个
     * Sheet；自定义实现须覆盖此方法才能支持多个 Sheet。默认组件按工作簿内的 Sheet 顺序处理，配置列表不决定执行顺序。
     */
    default ExcelImportResult read(InputStream input, List<? extends ExcelSheetImport<?>> sheets) {
        List<ExcelSheetImport<?>> specifications = List.copyOf(sheets);
        if (specifications.isEmpty()) {
            throw new IllegalArgumentException("At least one sheet specification is required");
        }
        if (specifications.size() == 1) {
            ExcelSheetImport<?> sheet = specifications.get(0);
            return readSheet(input, sheet);
        }
        throw new UnsupportedOperationException("Custom ExcelOperations must implement multi-sheet import");
    }

    private <T> ExcelImportResult readSheet(InputStream input, ExcelSheetImport<T> sheet) {
        return read(input, sheet.specification(), sheet.batchHandler());
    }

    default <T> long write(OutputStream output, Class<T> rowType, String sheetName, ExcelPageSource<T> source) {
        return write(output, ExcelExport.of(rowType, sheetName), source);
    }

    /** 正常返回写入的数据行数，不表示客户端已下载；失败时输出流可能已有部分内容。 */
    <T> long write(OutputStream output, ExcelExport<T> specification, ExcelPageSource<T> source);

    default <T> long write(OutputStream output, Class<T> rowType, String sheetName, List<T> rows) {
        return write(output, ExcelExport.of(rowType, sheetName), rows);
    }

    default <T> long write(OutputStream output, ExcelExport<T> specification, List<T> rows) {
        java.util.Objects.requireNonNull(rows, "rows");
        return write(output, specification, (page, size) -> {
            long offset = Math.multiplyExact(page, size);
            return offset >= rows.size() ? List.of()
                    : rows.subList((int) offset, (int) Math.min(offset + size, rows.size()));
        });
    }

}
