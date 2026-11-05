package quick.start.boot.excel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.write.handler.WriteHandler;
import org.apache.poi.ss.util.WorkbookUtil;

/**
 * 单次导出配置，直接接收 Fesod 原生转换器和处理器，保留组件分批写出及资源限制。 列表不可变；有状态处理器应每次导出新建，不跨请求共享。
 */
public record ExcelExport<T>(Class<T> rowType, String sheetName, List<Converter<?>> converters,
        List<WriteHandler> writeHandlers) {

    public ExcelExport {
        Objects.requireNonNull(rowType, "rowType");
        WorkbookUtil.validateSheetName(sheetName);
        converters = List.copyOf(converters);
        writeHandlers = List.copyOf(writeHandlers);
    }

    public static <T> ExcelExport<T> of(Class<T> rowType, String sheetName) {
        return new ExcelExport<>(rowType, sheetName, List.of(), List.of());
    }

    public ExcelExport<T> converter(Converter<?> converter) {
        var registered = new ArrayList<>(converters);
        registered.add(Objects.requireNonNull(converter, "converter"));
        return new ExcelExport<>(rowType, sheetName, registered, writeHandlers);
    }

    /** 可使用 Fesod 列宽、样式策略，以及 Sheet/Row/Cell/Workbook 处理器。 */
    public ExcelExport<T> writeHandler(WriteHandler handler) {
        var registered = new ArrayList<>(writeHandlers);
        registered.add(Objects.requireNonNull(handler, "handler"));
        return new ExcelExport<>(rowType, sheetName, converters, registered);
    }
}
