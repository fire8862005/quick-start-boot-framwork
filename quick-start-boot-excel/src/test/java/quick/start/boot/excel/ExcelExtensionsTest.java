package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.converters.ReadConverterContext;
import org.apache.fesod.sheet.converters.WriteConverterContext;
import org.apache.fesod.sheet.enums.CellDataTypeEnum;
import org.apache.fesod.sheet.metadata.data.WriteCellData;
import org.apache.fesod.sheet.write.handler.SheetWriteHandler;
import org.apache.fesod.sheet.write.handler.WriteHandler;
import org.apache.fesod.sheet.write.metadata.holder.WriteSheetHolder;
import org.apache.fesod.sheet.write.metadata.holder.WriteWorkbookHolder;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import quick.start.boot.excel.DefaultExcelOperationsTest.UserRow;

class ExcelExtensionsTest {

    private static ValidatorFactory factory;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private ExcelOperations operations(long importRows, long exportRows) {
        return new DefaultExcelOperations(
                new ExcelProperties(true, 2, DataSize.ofMegabytes(1), importRows, 2, exportRows, 2),
                factory.getValidator());
    }

    @Test
    void importConverterComposesWithFieldAndBusinessValidationBatchingAndBoundedErrors() throws Exception {
        var base = ExcelImport.of(UserRow.class);
        List<String> validated = new ArrayList<>();
        var specification = base.converter(new AgeReader()).sheet(0).headRows(1).validate(row -> {
            validated.add(row.data().getName());
            return "blocked".equals(row.data().getName()) ? List.of(new ExcelViolation("name", "用户不可用")) : List.of();
        });
        var input = new TrackedInput(book(List.of(List.of("a", "20岁"), List.of("negative", "-1岁"), List.of("", "10岁"),
                List.of("bad", "unknown"), List.of("blocked", "20岁"), List.of("b", "30岁"), List.of("c", "40岁"))));
        List<List<UserRow>> batches = new ArrayList<>();
        var result = operations(10, 10).read(input, specification, batches::add);
        assertThat(result.totalRows()).isEqualTo(7);
        assertThat(result.processedRows()).isEqualTo(3);
        assertThat(result.rejectedRows()).isEqualTo(4);
        assertThat(result.pendingRows()).isZero();
        assertThat(result.errorCount()).isEqualTo(4);
        assertThat(result.errorsTruncated()).isTrue();
        assertThat(result.errors()).extracting(ExcelError::kind)
            .containsExactly(ExcelError.Kind.VALIDATION, ExcelError.Kind.VALIDATION);
        assertThat(batches).extracting(List::size).containsExactly(2, 1);
        assertThat(batches.stream().flatMap(List::stream).map(UserRow::getAge)).containsExactly(20, 30, 40);
        assertThat(validated).containsExactly("a", "blocked", "b", "c");
        assertThat(input.closed).isFalse();
        assertThat(base.converters()).isEmpty();
        assertThat(specification.converters()).hasSize(1);
        assertThatThrownBy(() -> specification.converters().clear()).isInstanceOf(UnsupportedOperationException.class);

        var conversion = operations(10, 10).read(new ByteArrayInputStream(book(List.of(List.of("bad", "unknown")))),
                specification, batch -> {
                    throw new AssertionError("转换失败行不能交给业务");
                });
        assertThat(conversion.errors()).singleElement().satisfies(error -> {
            assertThat(error.kind()).isEqualTo(ExcelError.Kind.CONVERSION);
            assertThat(error.rowNumber()).isEqualTo(2);
            assertThat(error.columnNumber()).isEqualTo(2);
            assertThat(error.field()).isEqualTo("age");
            assertThat(error.message()).doesNotContain("unknown");
        });
    }

    @Test
    void importConvertersStayLocalToTheirSheet() {
        var output = new ByteArrayOutputStream();
        try (var writer = FesodSheet.write(output, UserRow.class).autoCloseStream(false).build()) {
            writer.write(List.of(List.of("a", "20岁")), FesodSheet.writerSheet(0, "converted").build());
            writer.write(List.of(List.of("b", "30岁")), FesodSheet.writerSheet(1, "plain").build());
        }
        List<UserRow> converted = new ArrayList<>();
        var result = operations(10, 10).read(new ByteArrayInputStream(output.toByteArray()), List.of(
                ExcelSheetImport.of(ExcelImport.of(UserRow.class).converter(new AgeReader()), converted::addAll),
                ExcelSheetImport.of(ExcelImport.of(UserRow.class).sheet(1), rows -> {
                    throw new AssertionError("Sheet converter leaked");
                })));
        assertThat(converted).extracting(UserRow::getAge).containsExactly(20);
        assertThat(result.processedRows()).isOne();
        assertThat(result.rejectedRows()).isOne();
        assertThat(result.errors()).singleElement().satisfies(error -> {
            assertThat(error.sheetNo()).isEqualTo(1);
            assertThat(error.kind()).isEqualTo(ExcelError.Kind.CONVERSION);
        });
    }

    @Test
    void importConverterDoesNotBypassRowAndFileLimitsOrBatchFailure() throws Exception {
        byte[] content = book(List.of(List.of("a", "20岁"), List.of("b", "30岁")));
        var specification = ExcelImport.of(UserRow.class).converter(new AgeReader());
        assertThatThrownBy(() -> operations(1, 10).read(new ByteArrayInputStream(content), specification, batch -> {
        })).isInstanceOfSatisfying(ExcelImportException.class, exception -> {
            assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.LIMIT);
            assertThat(exception.result().pendingRows()).isOne();
        });
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var limited = new DefaultExcelOperations(new ExcelProperties(true, 2, DataSize.ofBytes(1), 10, 2, 10, 2),
                    validatorFactory.getValidator());
            assertThatThrownBy(() -> limited.read(new ByteArrayInputStream(content), specification, batch -> {
            })).isInstanceOfSatisfying(ExcelImportException.class,
                    exception -> assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.LIMIT));
        }
        IllegalStateException failure = new IllegalStateException("数据库不可用");
        assertThatThrownBy(() -> operations(10, 10).read(new ByteArrayInputStream(content), specification, batch -> {
            throw failure;
        })).isInstanceOfSatisfying(ExcelImportException.class, exception -> {
            assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.PROCESSING);
            assertThat(exception).hasCause(failure);
            assertThat(exception.result().pendingRows()).isEqualTo(2);
        });
    }

    @Test
    void exportExtensionsApplyToEverySplitSheetAndDoNotLeakIntoTheNextExport() throws Exception {
        AtomicInteger sheets = new AtomicInteger();
        SheetWriteHandler handler = new SheetWriteHandler() {
            @Override
            public void afterSheetCreate(WriteWorkbookHolder workbook, WriteSheetHolder sheet) {
                sheet.getSheet().createFreezePane(0, 1);
                sheet.getSheet().setColumnWidth(0, 25 * 256);
                sheets.incrementAndGet();
            }
        };
        var base = ExcelExport.of(UserRow.class, "用户");
        var specification = base.converter(new AgeWriter()).writeHandler(handler);
        List<UserRow> rows = List.of(new UserRow("a", 20), new UserRow("b", 30), new UserRow("c", 40));
        var output = new TrackedOutput();
        assertThat(operations(10, 10).write(output, specification, rows)).isEqualTo(3);
        assertThat(output.closed).isFalse();
        assertThat(sheets).hasValue(2);
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(output.toByteArray()))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(2);
            for (var sheet : workbook) {
                assertThat(sheet.getPaneInformation().isFreezePane()).isTrue();
                assertThat(sheet.getColumnWidth(0)).isEqualTo(25 * 256);
                assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).endsWith("岁");
            }
        }
        var plain = new ByteArrayOutputStream();
        operations(10, 10).write(plain, base, rows);
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(plain.toByteArray()))) {
            assertThat(workbook.getSheetAt(0).getPaneInformation()).isNull();
            assertThat(workbook.getSheetAt(0).getRow(1).getCell(1).getNumericCellValue()).isEqualTo(20);
        }
        assertThat(sheets).hasValue(2);
        assertThat(base.converters()).isEmpty();
        assertThat(base.writeHandlers()).isEmpty();
    }

    @Test
    void exportWithExtensionsStillEnforcesPageAndTotalLimitsAndPropagatesHandlerFailures() {
        var specification = ExcelExport.of(UserRow.class, "用户").converter(new AgeWriter());
        var output = new TrackedOutput();
        var row = new UserRow("a", 20);
        assertThatThrownBy(() -> operations(10, 2).write(output, specification, List.of(row, row, row)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("row limit");
        assertThatThrownBy(
                () -> operations(10, 10).write(output, specification, (page, size) -> List.of(row, row, row)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("page size");
        IllegalStateException failure = new IllegalStateException("样式处理失败");
        var failing = specification.writeHandler(new SheetWriteHandler() {
            @Override
            public void afterSheetCreate(WriteWorkbookHolder workbook, WriteSheetHolder sheet) {
                throw failure;
            }
        });
        assertThatThrownBy(() -> operations(10, 10).write(output, failing, List.of(row))).isSameAs(failure);
        assertThat(output.closed).isFalse();
    }

    @Test
    void extensionSpecificationsCopyListsAndRejectNullEntries() {
        var converters = new ArrayList<Converter<?>>();
        var handlers = new ArrayList<WriteHandler>();
        converters.add(new AgeReader());
        var imported = new ExcelImport<>(UserRow.class, 0, 1, row -> List.of(), converters);
        var exported = new ExcelExport<>(UserRow.class, "用户", converters, handlers);
        converters.clear();
        handlers.add(new SheetWriteHandler() {
        });
        assertThat(imported.converters()).hasSize(1);
        assertThat(exported.converters()).hasSize(1);
        assertThat(exported.writeHandlers()).isEmpty();
        assertThatThrownBy(() -> imported.converter(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> imported.rowErrorPolicy(null)).isInstanceOf(NullPointerException.class);
        assertThat(imported.rowErrorPolicy()).isEqualTo(ExcelRowErrorPolicy.CONTINUE);
        assertThat(new ExcelImport<>(UserRow.class, 0, 1, row -> List.of()).rowErrorPolicy())
            .isEqualTo(ExcelRowErrorPolicy.CONTINUE);
        var configured = imported.rowErrorPolicy(ExcelRowErrorPolicy.FAIL_FAST)
            .sheet(1)
            .headRows(2)
            .validate(row -> List.of())
            .converter(new AgeReader());
        assertThat(configured.rowErrorPolicy()).isEqualTo(ExcelRowErrorPolicy.FAIL_FAST);
        assertThat(configured.converters()).hasSize(2);
        assertThat(configured.sheetNo()).isEqualTo(1);
        assertThat(configured.headRows()).isEqualTo(2);
        assertThatThrownBy(() -> exported.converter(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> exported.writeHandler(null)).isInstanceOf(NullPointerException.class);
    }

    private static byte[] book(List<List<String>> rows) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("用户");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("姓名");
            header.createCell(1).setCellValue("年龄");
            for (int index = 0; index < rows.size(); index++) {
                var row = sheet.createRow(index + 1);
                row.createCell(0).setCellValue(rows.get(index).get(0));
                row.createCell(1).setCellValue(rows.get(index).get(1));
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static final class AgeReader implements Converter<Integer> {

        @Override
        public Class<?> supportJavaTypeKey() {
            return Integer.class;
        }

        @Override
        public CellDataTypeEnum supportExcelTypeKey() {
            return CellDataTypeEnum.STRING;
        }

        @Override
        public Integer convertToJavaData(ReadConverterContext<?> context) {
            String value = context.getReadCellData().getStringValue();
            if (!value.endsWith("岁")) {
                throw new IllegalArgumentException("年龄格式不符");
            }
            return Integer.valueOf(value.substring(0, value.length() - 1));
        }

    }

    private static final class AgeWriter implements Converter<Integer> {

        @Override
        public Class<?> supportJavaTypeKey() {
            return Integer.class;
        }

        @Override
        public CellDataTypeEnum supportExcelTypeKey() {
            return null;
        }

        @Override
        public WriteCellData<?> convertToExcelData(WriteConverterContext<Integer> context) {
            return new WriteCellData<>(context.getValue() + "岁");
        }

    }

    private static final class TrackedInput extends ByteArrayInputStream {

        private boolean closed;

        private TrackedInput(byte[] bytes) {
            super(bytes);
        }

        @Override
        public void close() {
            closed = true;
        }

    }

    private static final class TrackedOutput extends ByteArrayOutputStream {

        private boolean closed;

        @Override
        public void close() {
            closed = true;
        }

    }

}
