package quick.start.boot.excel;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.exception.ExcelDataConvertException;
import org.apache.fesod.sheet.metadata.Head;
import org.apache.fesod.sheet.metadata.data.ReadCellData;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.apache.fesod.sheet.util.ConverterUtils;

/** 每次读取独占状态；按策略处理行错误，结构和处理异常必须传播。 */
final class ExcelImportListener<T> implements ReadListener<T> {

    private final ExcelProperties limits;

    private final Validator validator;

    private final ExcelImport<T> specification;

    private final Consumer<List<T>> handler;

    private final ExcelImportTracker tracker;

    private final List<T> batch = new ArrayList<>();

    private boolean headerChecked;

    private boolean finished;

    ExcelImportListener(ExcelProperties limits, Validator validator, ExcelImport<T> specification,
            Consumer<List<T>> handler, ExcelImportTracker tracker) {
        this.limits = limits;
        this.validator = validator;
        this.specification = specification;
        this.handler = handler;
        this.tracker = tracker;
    }

    @Override
    public void invokeHead(Map<Integer, ReadCellData<?>> cells, AnalysisContext context) {
        if (context.readRowHolder().getRowIndex() + 1 != specification.headRows()) {
            return;
        }
        Map<Integer, String> titles = ConverterUtils.convertToStringMap(cells, context);
        Map<Integer, Head> heads = context.currentReadHolder().excelReadHeadProperty().getHeadMap();
        if (heads.isEmpty()) {
            throw abort(ExcelImportException.Reason.FORMAT, "Excel 行类型没有可映射的列", null);
        }
        for (Head head : heads.values()) {
            List<String> names = head.getHeadNameList();
            String expected = names.get(names.size() - 1);
            boolean indexed = head.getForceIndex() || !head.getForceName();
            long matches = titles.values()
                .stream()
                .filter(value -> value != null && expected.equals(value.trim()))
                .count();
            String actual = titles.get(head.getColumnIndex());
            if (indexed ? actual == null || !expected.equals(actual.trim()) : matches != 1) {
                throw abort(ExcelImportException.Reason.FORMAT, "Excel 表头缺少、重复或位置不符：" + head.getFieldName(), null);
            }
        }
        headerChecked = true;
    }

    @Override
    public void invoke(T data, AnalysisContext context) {
        requireHeader();
        countRow();
        ExcelRow<T> row = row(data, context);
        if (!validate(row, context)) {
            stopOnRowError();
            return;
        }
        batch.add(data);
        if (batch.size() == limits.batchSize()) {
            flush();
        }
    }

    private boolean validate(ExcelRow<T> row, AnalysisContext context) {
        try {
            var violations = validator.validate(row.data())
                .stream()
                .sorted(Comparator
                    .comparing((ConstraintViolation<T> violation) -> violation.getPropertyPath().toString())
                    .thenComparing(ConstraintViolation::getMessage))
                .toList();
            if (!violations.isEmpty()) {
                tracker.reject();
                for (var violation : violations) {
                    String field = violation.getPropertyPath().toString();
                    addError(row, column(field, context), field, ExcelError.Kind.VALIDATION, violation.getMessage());
                }
                return false;
            }
            List<ExcelViolation> businessErrors = List.copyOf(specification.validator().validate(row));
            if (!businessErrors.isEmpty()) {
                tracker.reject();
                for (ExcelViolation violation : businessErrors) {
                    addError(row, column(violation.field(), context), violation.field(), ExcelError.Kind.BUSINESS,
                            violation.message());
                }
                return false;
            }
        }
        catch (RuntimeException exception) {
            throw abort(ExcelImportException.Reason.PROCESSING, "Excel 行校验执行失败", exception);
        }
        return true;
    }

    @Override
    public void onException(Exception exception, AnalysisContext context) throws Exception {
        if (tracker.failure() != null) {
            throw tracker.failure();
        }
        if (exception instanceof ExcelDataConvertException conversion
                && conversion.getRowIndex() >= specification.headRows()) {
            requireHeader();
            tracker.countRow();
            tracker.reject();
            Head head = context.currentReadHolder()
                .excelReadHeadProperty()
                .getHeadMap()
                .get(conversion.getColumnIndex());
            addError(row(null, context), conversion.getColumnIndex() + 1, head == null ? null : head.getFieldName(),
                    ExcelError.Kind.CONVERSION, "单元格类型或格式不匹配");
            stopOnRowError();
            return;
        }
        throw exception;
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        requireHeader();
        flush();
        finished = true;
    }

    void requireFinished() {
        if (!finished) {
            throw abort(ExcelImportException.Reason.FORMAT, "指定的 Sheet 不存在或未完成读取", null);
        }
    }

    ExcelImportResult result() {
        return tracker.result();
    }

    ExcelImportException failure() {
        return tracker.failure();
    }

    private void stopOnRowError() {
        if (specification.rowErrorPolicy() == ExcelRowErrorPolicy.FAIL_FAST) {
            throw abort(ExcelImportException.Reason.ROW_ERROR, "Excel 遇到行错误，已按策略中止", null);
        }
    }

    private void countRow() {
        tracker.countRow();
    }

    private void requireHeader() {
        if (!headerChecked) {
            throw abort(ExcelImportException.Reason.FORMAT, "Excel 缺少完整表头", null);
        }
    }

    private void flush() {
        if (batch.isEmpty()) {
            return;
        }
        try {
            handler.accept(List.copyOf(batch));
        }
        catch (RuntimeException exception) {
            throw abort(ExcelImportException.Reason.PROCESSING, "Excel 批次处理失败", exception);
        }
        tracker.processed(batch.size());
        batch.clear();
    }

    private ExcelRow<T> row(T data, AnalysisContext context) {
        return new ExcelRow<>(context.readSheetHolder().getSheetNo(), context.readSheetHolder().getSheetName(),
                context.readRowHolder().getRowIndex() + 1, data);
    }

    private Integer column(String field, AnalysisContext context) {
        return context.currentReadHolder()
            .excelReadHeadProperty()
            .getHeadMap()
            .values()
            .stream()
            .filter(head -> Objects.equals(head.getFieldName(), field))
            .map(head -> head.getColumnIndex() + 1)
            .findFirst()
            .orElse(null);
    }

    private void addError(ExcelRow<T> row, Integer column, String field, ExcelError.Kind kind, String message) {
        tracker.addError(new ExcelError(row.sheetNo(), row.sheetName(), row.rowNumber(), column, field, kind, message));
    }

    private ExcelImportException abort(ExcelImportException.Reason reason, String message, Throwable cause) {
        return tracker.abort(reason, message, cause);
    }

}
