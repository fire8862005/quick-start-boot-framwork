package quick.start.boot.excel;

import java.util.List;
import java.util.ArrayList;
import java.util.Objects;
import org.apache.fesod.sheet.converters.Converter;

/** 每次导入独立创建的不可变配置；不改变组件全局资源上限。 */
public record ExcelImport<T>(Class<T> rowType, int sheetNo, int headRows, ExcelRowValidator<T> validator,
        List<Converter<?>> converters, ExcelRowErrorPolicy rowErrorPolicy) {

    public ExcelImport {
        Objects.requireNonNull(rowType, "rowType");
        Objects.requireNonNull(validator, "validator");
        Objects.requireNonNull(rowErrorPolicy, "rowErrorPolicy");
        converters = List.copyOf(converters);
        if (sheetNo < 0 || headRows < 1) {
            throw new IllegalArgumentException("sheetNo must be nonnegative and headRows must be positive");
        }
    }

    public ExcelImport(Class<T> rowType, int sheetNo, int headRows, ExcelRowValidator<T> validator) {
        this(rowType, sheetNo, headRows, validator, List.of());
    }

    public ExcelImport(Class<T> rowType, int sheetNo, int headRows, ExcelRowValidator<T> validator,
            List<Converter<?>> converters) {
        this(rowType, sheetNo, headRows, validator, converters, ExcelRowErrorPolicy.CONTINUE);
    }

    public static <T> ExcelImport<T> of(Class<T> rowType) {
        return new ExcelImport<>(rowType, 0, 1, row -> List.of());
    }

    public ExcelImport<T> sheet(int sheetNo) {
        return new ExcelImport<>(rowType, sheetNo, headRows, validator, converters, rowErrorPolicy);
    }

    public ExcelImport<T> headRows(int headRows) {
        return new ExcelImport<>(rowType, sheetNo, headRows, validator, converters, rowErrorPolicy);
    }

    public ExcelImport<T> validate(ExcelRowValidator<T> validator) {
        return new ExcelImport<>(rowType, sheetNo, headRows, validator, converters, rowErrorPolicy);
    }

    /** 注册 Fesod 原生转换器；类型转换后仍执行字段及业务校验。 */
    public ExcelImport<T> converter(Converter<?> converter) {
        var registered = new ArrayList<>(converters);
        registered.add(Objects.requireNonNull(converter, "converter"));
        return new ExcelImport<>(rowType, sheetNo, headRows, validator, registered, rowErrorPolicy);
    }

    /** 每次导入单独选择；默认 CONTINUE，不影响其他导入或组件资源上限。 */
    public ExcelImport<T> rowErrorPolicy(ExcelRowErrorPolicy rowErrorPolicy) {
        return new ExcelImport<>(rowType, sheetNo, headRows, validator, converters, rowErrorPolicy);
    }
}
