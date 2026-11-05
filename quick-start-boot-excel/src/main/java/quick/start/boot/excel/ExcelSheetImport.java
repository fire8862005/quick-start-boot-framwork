package quick.start.boot.excel;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** 一个 Sheet 的读取配置及其批次处理器。 */
public record ExcelSheetImport<T>(ExcelImport<T> specification, Consumer<List<T>> batchHandler) {

    public ExcelSheetImport {
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(batchHandler, "batchHandler");
    }

    public static <T> ExcelSheetImport<T> of(ExcelImport<T> specification, Consumer<List<T>> batchHandler) {
        return new ExcelSheetImport<>(specification, batchHandler);
    }

}
