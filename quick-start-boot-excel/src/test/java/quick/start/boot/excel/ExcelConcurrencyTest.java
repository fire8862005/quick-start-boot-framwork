package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.converters.ReadConverterContext;
import org.apache.fesod.sheet.converters.WriteConverterContext;
import org.apache.fesod.sheet.enums.CellDataTypeEnum;
import org.apache.fesod.sheet.metadata.data.WriteCellData;
import org.apache.fesod.sheet.write.handler.SheetWriteHandler;
import org.apache.fesod.sheet.write.metadata.holder.WriteSheetHolder;
import org.apache.fesod.sheet.write.metadata.holder.WriteWorkbookHolder;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.util.unit.DataSize;
import quick.start.boot.excel.DefaultExcelOperationsTest.UserRow;

class ExcelConcurrencyTest {

    private static ValidatorFactory factory;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private ExcelOperations operations() {
        return new DefaultExcelOperations(new ExcelProperties(true, 2, DataSize.ofMegabytes(1), 6, 1, 6, 2),
                factory.getValidator());
    }

    @ParameterizedTest
    @EnumSource(value = ExcelImportException.Reason.class, names = { "ROW_ERROR", "PROCESSING", "LIMIT" })
    void concurrentImportsKeepBatchesConvertersErrorsLimitsAndFailuresLocal(ExcelImportException.Reason reason)
            throws Exception {
        var excel = operations();
        byte[] normalA = book("a", false, 6);
        byte[] normalB = book("b", false, 6);
        byte[] errors = book("errors", true, 6);
        byte[] failing = book("failing", reason == ExcelImportException.Reason.ROW_ERROR, 7);
        runTogether(
                List.of(gate -> readNormal(excel, normalA, "a", gate), gate -> readNormal(excel, normalB, "b", gate),
                        gate -> readErrors(excel, errors, gate), gate -> readFailure(excel, failing, reason, gate)));
    }

    private static void readNormal(ExcelOperations excel, byte[] bytes, String tag, Runnable gate) {
        try (var input = new TrackedInput(bytes)) {
            List<List<UserRow>> batches = new ArrayList<>();
            var result = excel.read(input, specification(tag), batch -> accept(batches, batch, gate));
            assertThat(result).isEqualTo(new ExcelImportResult(6, 6, 0, 0, List.of()));
            assertBatches(batches, tag, 0, 1, 2, 3, 4, 5);
            assertThat(batches).extracting(List::size).containsExactly(2, 2, 2);
            assertThat(input.closed).isFalse();
        }
    }

    private static void readErrors(ExcelOperations excel, byte[] bytes, Runnable gate) {
        try (var input = new TrackedInput(bytes)) {
            List<List<UserRow>> batches = new ArrayList<>();
            var result = excel.read(input, specification("errors"), batch -> accept(batches, batch, gate));
            assertThat(result.totalRows()).isEqualTo(6);
            assertThat(result.processedRows()).isEqualTo(3);
            assertThat(result.rejectedRows()).isEqualTo(3);
            assertThat(result.errorCount()).isEqualTo(3);
            assertThat(result.pendingRows()).isZero();
            assertThat(result.errorsTruncated()).isTrue();
            assertThat(result.errors()).singleElement().satisfies(error -> {
                assertThat(error.kind()).isEqualTo(ExcelError.Kind.CONVERSION);
                assertThat(error.sheetName()).isEqualTo("errors");
                assertThat(error.rowNumber()).isEqualTo(4);
                assertThat(error.field()).isEqualTo("age");
            });
            assertBatches(batches, "errors", 0, 1, 5);
            assertThat(batches).extracting(List::size).containsExactly(2, 1);
            assertThat(input.closed).isFalse();
        }
    }

    private static void readFailure(ExcelOperations excel, byte[] bytes, ExcelImportException.Reason reason,
            Runnable gate) {
        try (var input = new TrackedInput(bytes)) {
            List<List<UserRow>> batches = new ArrayList<>();
            var specification = specification("failing").rowErrorPolicy(ExcelRowErrorPolicy.FAIL_FAST);
            var failure = catchThrowableOfType(ExcelImportException.class,
                    () -> excel.read(input, specification, batch -> {
                        accept(batches, batch, gate);
                        if (reason == ExcelImportException.Reason.PROCESSING) {
                            throw new IllegalStateException("failing callback");
                        }
                    }));
            assertThat(failure).isNotNull();
            assertThat(failure.reason()).isEqualTo(reason);
            switch (reason) {
                case ROW_ERROR -> {
                    assertThat(failure.result().totalRows()).isEqualTo(3);
                    assertThat(failure.result().processedRows()).isEqualTo(2);
                    assertThat(failure.result().rejectedRows()).isOne();
                    assertThat(failure.result().errors()).singleElement()
                        .satisfies(error -> assertThat(error.sheetName()).isEqualTo("failing"));
                    assertBatches(batches, "failing", 0, 1);
                }
                case PROCESSING -> {
                    assertThat(failure).hasCauseInstanceOf(IllegalStateException.class);
                    assertThat(failure.result()).isEqualTo(new ExcelImportResult(2, 0, 0, 0, List.of()));
                    assertThat(failure.result().pendingRows()).isEqualTo(2);
                    assertBatches(batches, "failing", 0, 1);
                }
                case LIMIT -> {
                    assertThat(failure.result()).isEqualTo(new ExcelImportResult(6, 6, 0, 0, List.of()));
                    assertBatches(batches, "failing", 0, 1, 2, 3, 4, 5);
                }
                default -> throw new AssertionError("Unexpected scenario: " + reason);
            }
            assertThat(input.closed).isFalse();
        }
    }

    private static ExcelImport<UserRow> specification(String tag) {
        return ExcelImport.of(UserRow.class).converter(new TaggedAge(tag, CellDataTypeEnum.STRING)).validate(row -> {
            assertThat(row.data().getName()).startsWith(tag + "-");
            return row.data().getName().equals("errors-4") ? List.of(new ExcelViolation("name", tag + " blocked"))
                    : List.of();
        });
    }

    private static void accept(List<List<UserRow>> batches, List<UserRow> batch, Runnable gate) {
        if (batches.isEmpty()) {
            gate.run();
        }
        batches.add(batch);
    }

    private static void assertBatches(List<List<UserRow>> batches, String tag, Integer... expectedAges) {
        var rows = batches.stream().flatMap(List::stream).toList();
        assertThat(rows).extracting(UserRow::getAge).containsExactly(expectedAges);
        assertThat(rows).allSatisfy(row -> assertThat(row.getName()).isEqualTo(tag + "-" + row.getAge()));
    }

    @Test
    void concurrentExportsKeepPagesSheetNamesConvertersHandlersAndStreamsLocal() throws Exception {
        var excel = operations();
        runTogether(List.of(gate -> write(excel, "first", 20, gate), gate -> write(excel, "second", 30, gate)));
    }

    private static void write(ExcelOperations excel, String tag, int width, Runnable gate) {
        List<String> createdSheets = new ArrayList<>();
        var specification = ExcelExport.of(UserRow.class, "users")
            .converter(new TaggedAge(tag, null))
            .writeHandler(new SheetWriteHandler() {
                @Override
                public void afterSheetCreate(WriteWorkbookHolder workbook, WriteSheetHolder sheet) {
                    createdSheets.add(sheet.getSheet().getSheetName());
                    sheet.getSheet().setColumnWidth(0, width * 256);
                }
            });
        try (var output = new TrackedOutput()) {
            List<Long> pages = new ArrayList<>();
            long count = excel.write(output, specification, (page, size) -> {
                if (page == 0) {
                    gate.run();
                }
                pages.add(page);
                assertThat(size).isEqualTo(2);
                return page == 3 ? List.of() : List.of(new UserRow(tag + "-" + page * 2, (int) page * 2),
                        new UserRow(tag + "-" + (page * 2 + 1), (int) page * 2 + 1));
            });
            assertThat(count).isEqualTo(6);
            assertThat(pages).containsExactly(0L, 1L, 2L, 3L);
            assertThat(createdSheets).containsExactly("users", "users-2", "users-3");
            assertThat(output.closed).isFalse();
            try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(output.toByteArray()))) {
                assertThat(workbook.getNumberOfSheets()).isEqualTo(3);
                for (int index = 0; index < 3; index++) {
                    var sheet = workbook.getSheetAt(index);
                    assertThat(sheet.getSheetName()).isEqualTo(createdSheets.get(index));
                    assertThat(sheet.getColumnWidth(0)).isEqualTo(width * 256);
                    assertThat(sheet.getLastRowNum()).isEqualTo(2);
                    for (int row = 1; row <= 2; row++) {
                        int age = index * 2 + row - 1;
                        assertThat(sheet.getRow(row).getCell(0).getStringCellValue()).isEqualTo(tag + "-" + age);
                        assertThat(sheet.getRow(row).getCell(1).getStringCellValue()).isEqualTo(tag + ":" + age);
                    }
                }
            }
        }
        catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private static byte[] book(String tag, boolean errors, int count) {
        var output = new ByteArrayOutputStream();
        List<List<String>> rows = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            String age = errors && index == 2 ? "invalid" : tag + ":" + (errors && index == 3 ? -1 : index);
            rows.add(List.of(tag + "-" + index, age));
        }
        FesodSheet.write(output, UserRow.class).autoCloseStream(false).sheet(tag).doWrite(rows);
        return output.toByteArray();
    }

    private static void runTogether(List<Consumer<Runnable>> tasks) throws Exception {
        var entered = new CountDownLatch(tasks.size());
        var release = new CountDownLatch(1);
        Runnable gate = () -> {
            entered.countDown();
            try {
                assertThat(release.await(20, TimeUnit.SECONDS)).as("release active tasks").isTrue();
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError(exception);
            }
        };
        var executor = Executors.newFixedThreadPool(tasks.size());
        try {
            var futures = tasks.stream().map(task -> executor.submit(() -> task.accept(gate))).toList();
            assertThat(entered.await(20, TimeUnit.SECONDS)).as("all tasks overlap inside Excel processing").isTrue();
            release.countDown();
            for (var future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        }
        finally {
            release.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(20, TimeUnit.SECONDS)).isTrue();
        }
    }

    private record TaggedAge(String tag, CellDataTypeEnum excelType) implements Converter<Integer> {

        @Override
        public Class<?> supportJavaTypeKey() {
            return Integer.class;
        }

        @Override
        public CellDataTypeEnum supportExcelTypeKey() {
            return excelType;
        }

        @Override
        public Integer convertToJavaData(ReadConverterContext<?> context) {
            String value = context.getReadCellData().getStringValue();
            if (!value.startsWith(tag + ":")) {
                throw new IllegalArgumentException("Unexpected task tag");
            }
            return Integer.valueOf(value.substring(tag.length() + 1));
        }

        @Override
        public WriteCellData<?> convertToExcelData(WriteConverterContext<Integer> context) {
            return new WriteCellData<>(tag + ":" + context.getValue());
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
