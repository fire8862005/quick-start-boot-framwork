package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.util.unit.DataSize;

class DefaultExcelOperationsTest {

    private static ValidatorFactory factory;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private ExcelOperations operations(int batch, long bytes, long imports, int errors, long exports, int perSheet) {
        return new DefaultExcelOperations(
                new ExcelProperties(true, batch, DataSize.ofBytes(bytes), imports, errors, exports, perSheet),
                factory.getValidator());
    }

    private ExcelOperations operations() {
        return operations(2, 1_000_000, 100, 10, 100, 3);
    }

    @Test
    void batchesOnlyValidRowsAndReportsPhysicalPositionsWithoutRawValues() throws Exception {
        byte[] bytes = book(
                List.of(List.of("姓名", "年龄"), List.of("a", 10), List.of("", 10), List.of("secret-value", "not-a-number"),
                        List.of("blocked", 1), List.of("b", 2), List.of(), List.of("c", 3)));
        var input = new TrackedInput(bytes);
        List<List<UserRow>> batches = new ArrayList<>();
        List<Integer> validated = new ArrayList<>();
        var specification = ExcelImport.of(UserRow.class).validate(row -> {
            validated.add(row.rowNumber());
            return row.data().getName().equals("blocked") ? List.of(new ExcelViolation("name", "用户不可用")) : List.of();
        });
        var result = operations().read(input, specification, batches::add);
        assertThat(result.totalRows()).isEqualTo(6);
        assertThat(result.processedRows()).isEqualTo(3);
        assertThat(result.rejectedRows()).isEqualTo(3);
        assertThat(result.pendingRows()).isZero();
        assertThat(result.errorCount()).isEqualTo(3);
        assertThat(result.errorsTruncated()).isFalse();
        assertThat(batches).extracting(List::size).containsExactly(2, 1);
        assertThat(batches.stream().flatMap(List::stream).map(UserRow::getName)).containsExactly("a", "b", "c");
        assertThat(validated).containsExactly(2, 5, 6, 8);
        assertThat(result.errors()).extracting(ExcelError::kind)
            .containsExactly(ExcelError.Kind.VALIDATION, ExcelError.Kind.CONVERSION, ExcelError.Kind.BUSINESS);
        assertThat(result.errors()).extracting(ExcelError::rowNumber).containsExactly(3, 4, 5);
        assertThat(result.errors()).extracting(ExcelError::columnNumber).containsExactly(1, 2, 1);
        assertThat(result.errors()).allSatisfy(error -> {
            assertThat(error.sheetNo()).isZero();
            assertThat(error.sheetName()).isEqualTo("用户");
        });
        assertThat(result.toString()).doesNotContain("secret-value", "not-a-number");
        assertThat(input.closed).isFalse();
        assertThatThrownBy(() -> batches.get(0).clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void boundsErrorSamplesButKeepsAccurateRowAndErrorCounts() throws Exception {
        var bytes = book(List.of(List.of("姓名", "年龄"), List.of("", -1), List.of("", -2), List.of("", -3)));
        var result = operations(2, 100_000, 10, 2, 10, 3).read(new ByteArrayInputStream(bytes), UserRow.class,
                batch -> {
                    throw new AssertionError("Invalid rows reached handler");
                });
        assertThat(result.rejectedRows()).isEqualTo(3);
        assertThat(result.processedRows()).isZero();
        assertThat(result.errorCount()).isEqualTo(6);
        assertThat(result.errors()).hasSize(2);
        assertThat(result.errorsTruncated()).isTrue();
    }

    @Test
    void conversionFailuresCountTowardTheRowLimit() throws Exception {
        var bytes = book(List.of(List.of("姓名", "年龄"), List.of("a", "bad"), List.of("b", "bad"), List.of("c", "bad")));
        var exception = catchThrowableOfType(() -> operations(2, 100_000, 2, 10, 10, 3)
            .read(new ByteArrayInputStream(bytes), UserRow.class, batch -> {
            }), ExcelImportException.class);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.LIMIT);
        assertThat(exception.result().rejectedRows()).isEqualTo(2);
        assertThat(exception.result().totalRows()).isEqualTo(2);
        assertThat(exception).hasMessageContaining("max-import-rows=2").hasMessageContaining("请拆分文件后重试");
    }

    @ParameterizedTest
    @EnumSource(ExcelRowErrorPolicy.class)
    void stopsOnBatchFailureWithoutRetryAndPreservesAcknowledgedCounts(ExcelRowErrorPolicy policy) throws Exception {
        var bytes = book(List.of(List.of("姓名", "年龄"), List.of("a", 1), List.of("b", 2), List.of("c", 3),
                List.of("d", 4), List.of("e", 5)));
        AtomicInteger calls = new AtomicInteger();
        IllegalStateException databaseFailure = new IllegalStateException("database unavailable");
        var exception = catchThrowableOfType(() -> operations().read(new ByteArrayInputStream(bytes),
                ExcelImport.of(UserRow.class).rowErrorPolicy(policy), batch -> {
                    if (calls.incrementAndGet() == 2) {
                        throw databaseFailure;
                    }
                }), ExcelImportException.class);
        assertThat(calls).hasValue(2);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.PROCESSING);
        assertThat(exception).hasCause(databaseFailure);
        assertThat(exception.result().processedRows()).isEqualTo(2);
        assertThat(exception.result().totalRows()).isEqualTo(4);
        assertThat(exception.result().pendingRows()).isEqualTo(2);
        assertThat(exception.result().errors()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(ExcelRowErrorPolicy.class)
    void distinguishesBusinessValidatorFailureFromRejectedRows(ExcelRowErrorPolicy policy) throws Exception {
        var bytes = book(List.of(List.of("姓名", "年龄"), List.of("a", 1)));
        var exception = catchThrowableOfType(() -> operations().read(new ByteArrayInputStream(bytes),
                ExcelImport.of(UserRow.class).rowErrorPolicy(policy).validate(row -> {
                    throw new IllegalStateException("lookup failed");
                }), batch -> {
                }), ExcelImportException.class);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.PROCESSING);
        assertThat(exception.result().rejectedRows()).isZero();
        assertThat(exception.result().pendingRows()).isOne();
    }

    @ParameterizedTest
    @EnumSource(ExcelRowErrorPolicy.class)
    void supportsReorderedColumnsAndRejectsMissingOrDuplicateHeadersBeforeProcessing(ExcelRowErrorPolicy policy)
            throws Exception {
        var bytes = book(List.of(List.of("年龄", "姓名"), List.of(18, "a")));
        List<UserRow> saved = new ArrayList<>();
        operations().read(new ByteArrayInputStream(bytes), UserRow.class, saved::addAll);
        assertThat(saved).singleElement().satisfies(row -> {
            assertThat(row.getName()).isEqualTo("a");
            assertThat(row.getAge()).isEqualTo(18);
        });
        for (var headers : List.of(List.of("姓名"), List.of("姓名", "年龄", "姓名"))) {
            byte[] invalid = book(List.of(headers, List.of("a", 1)));
            var exception = catchThrowableOfType(() -> operations().read(new ByteArrayInputStream(invalid),
                    ExcelImport.of(UserRow.class).rowErrorPolicy(policy), batch -> {
                        throw new AssertionError("Invalid headers reached handler");
                    }), ExcelImportException.class);
            assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.FORMAT);
            assertThat(exception.result().totalRows()).isZero();
        }
    }

    @Test
    void rejectsMissingSheetEmptyWorkbookAndMalformedFiles() throws Exception {
        var bytes = book(List.of(List.of("姓名", "年龄")));
        for (var input : List.of(bytes, new byte[0], "not xlsx".getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            var exception = catchThrowableOfType(() -> operations().read(new ByteArrayInputStream(input),
                    ExcelImport.of(UserRow.class).sheet(1), batch -> {
                    }), ExcelImportException.class);
            assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.FORMAT);
        }
        var exception = catchThrowableOfType(
                () -> operations().read(new ByteArrayInputStream(book(List.of())), UserRow.class, batch -> {
                }), ExcelImportException.class);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.FORMAT);
    }

    @ParameterizedTest
    @EnumSource(ExcelRowErrorPolicy.class)
    void enforcesInputByteLimitAndLeavesCallerStreamOpen(ExcelRowErrorPolicy policy) throws Exception {
        var bytes = book(List.of(List.of("姓名", "年龄"), List.of("a", 1)));
        var input = new TrackedInput(bytes);
        var exception = catchThrowableOfType(() -> operations(2, bytes.length - 1, 10, 10, 10, 3).read(input,
                ExcelImport.of(UserRow.class).rowErrorPolicy(policy), batch -> {
                }), ExcelImportException.class);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.LIMIT);
        assertThat(input.closed).isFalse();
        assertThat(exception).hasMessageContaining("max-file-size=" + (bytes.length - 1) + " bytes")
            .hasMessageContaining("请拆分文件后重试");
        var exact = operations(2, bytes.length, 10, 10, 10, 3).read(new ByteArrayInputStream(bytes), UserRow.class,
                batch -> {
                });
        assertThat(exact.processedRows()).isOne();
    }

    @Test
    void writesPagesSplitsSheetsAndPreservesValuesAndStreamOwnership() throws Exception {
        TrackedOutput output = new TrackedOutput();
        List<Long> pages = new ArrayList<>();
        List<Integer> sizes = new ArrayList<>();
        long count = operations().write(output, UserRow.class, "用户", (page, size) -> {
            pages.add(page);
            sizes.add(size);
            // 非空短页仍继续读取，数据源可使用内部游标。
            return page < 4 ? List.of(new UserRow("u" + page, (int) page)) : List.of();
        });
        assertThat(count).isEqualTo(4);
        assertThat(pages).containsExactly(0L, 1L, 2L, 3L, 4L);
        assertThat(sizes).containsOnly(2);
        assertThat(output.closed).isFalse();
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(output.toByteArray()))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(2);
            var first = workbook.getSheetAt(0);
            assertThat(first.getSheetName()).isEqualTo("用户");
            assertThat(first.getLastRowNum()).isEqualTo(3);
            assertThat(first.getRow(0).getCell(0).getStringCellValue()).isEqualTo("姓名");
            assertThat(first.getRow(1).getCell(0).getStringCellValue()).isEqualTo("u0");
            assertThat(workbook.getSheetAt(1).getSheetName()).isEqualTo("用户-2");
            assertThat(workbook.getSheetAt(1).getRow(1).getCell(0).getStringCellValue()).isEqualTo("u3");
        }
    }

    @Test
    void splitSheetNamesStayUniqueWhenOriginalNameAlreadyEndsWithTheGeneratedSuffix() throws Exception {
        var output = new ByteArrayOutputStream();
        var row = new UserRow("a", 1);
        String name = "a".repeat(29) + "-2";
        operations(2, 100_000, 10, 10, 10, 1).write(output, UserRow.class, name, List.of(row, row, row));
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(output.toByteArray()))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(3);
            assertThat(workbook.getSheetName(0)).isEqualTo(name);
            assertThat(workbook.getSheetName(1)).isEqualTo("a".repeat(29) + "-3");
            assertThat(workbook.getSheetName(2)).isEqualTo("a".repeat(29) + "-4");
        }
    }

    @Test
    void supportsMultipleHeaderRowsAndChecksExplicitColumnIndexes() throws Exception {
        var bytes = book(List.of(List.of("用户信息", "用户信息"), List.of("姓名", "年龄"), List.of("a", 1)));
        var result = operations().read(new ByteArrayInputStream(bytes), ExcelImport.of(UserRow.class).headRows(2),
                batch -> assertThat(batch).extracting(UserRow::getName).containsExactly("a"));
        assertThat(result.processedRows()).isOne();
        byte[] reordered = book(List.of(List.of("年龄", "姓名"), List.of(1, "a")));
        var exception = catchThrowableOfType(
                () -> operations().read(new ByteArrayInputStream(reordered), IndexedRow.class, batch -> {
                }), ExcelImportException.class);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.FORMAT);
        assertThat(exception.result().totalRows()).isZero();
    }

    @ParameterizedTest
    @EnumSource(ExcelRowErrorPolicy.class)
    void rowLimitLeavesUnacknowledgedBufferedRowsPending(ExcelRowErrorPolicy policy) throws Exception {
        var bytes = book(List.of(List.of("姓名", "年龄"), List.of("a", 1), List.of("b", 2)));
        var exception = catchThrowableOfType(() -> operations(2, 100_000, 1, 10, 10, 3)
            .read(new ByteArrayInputStream(bytes), ExcelImport.of(UserRow.class).rowErrorPolicy(policy), batch -> {
                throw new AssertionError("Incomplete batch should not be flushed after a limit failure");
            }), ExcelImportException.class);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.LIMIT);
        assertThat(exception.result().totalRows()).isOne();
        assertThat(exception.result().processedRows()).isZero();
        assertThat(exception.result().pendingRows()).isOne();
    }

    @Test
    void writesEmptyTemplateAndSupportsListConvenienceAndSheetSelection() throws Exception {
        var output = new ByteArrayOutputStream();
        assertThat(operations().write(output, UserRow.class, "用户", List.of())).isZero();
        var empty = operations().read(new ByteArrayInputStream(output.toByteArray()), UserRow.class, batch -> {
        });
        assertThat(empty.totalRows()).isZero();
        output.reset();
        var rows = List.of(new UserRow("a", 1), new UserRow("b", 2), new UserRow("c", 3), new UserRow("d", 4));
        assertThat(operations().write(output, UserRow.class, "用户", rows)).isEqualTo(4);
        var selected = operations().read(new ByteArrayInputStream(output.toByteArray()),
                ExcelImport.of(UserRow.class).sheet(1),
                batch -> assertThat(batch).extracting(UserRow::getName).containsExactly("d"));
        assertThat(selected.processedRows()).isOne();
    }

    @Test
    void readsMultipleSheetsWithIndependentModelsAndSharedWorkbookLimits() throws Exception {
        byte[] bytes = multiSheetBook();
        List<UserRow> users = new ArrayList<>();
        List<IndexedRow> departments = new ArrayList<>();
        var input = new TrackedInput(bytes);
        var result = operations()
            .read(input, List.of(ExcelSheetImport.of(ExcelImport.of(UserRow.class).sheet(0), users::addAll),
                    ExcelSheetImport.of(ExcelImport.of(IndexedRow.class).sheet(1).headRows(2), departments::addAll)));

        assertThat(result.totalRows()).isEqualTo(2);
        assertThat(result.processedRows()).isEqualTo(2);
        assertThat(result.pendingRows()).isZero();
        assertThat(users).singleElement().satisfies(user -> {
            assertThat(user.getName()).isEqualTo("张三");
            assertThat(user.getAge()).isEqualTo(20);
        });
        assertThat(departments).singleElement().satisfies(department -> {
            assertThat(department.getName()).isEqualTo("研发部");
            assertThat(department.getAge()).isEqualTo(8);
        });
        assertThat(input.closed).isFalse();

        var errors = operations(2, 1_000_000, 10, 1, 10, 3).read(new ByteArrayInputStream(multiSheetBookWithErrors()),
                List.of(ExcelSheetImport.of(ExcelImport.of(UserRow.class).sheet(0), batch -> {
                }), ExcelSheetImport.of(ExcelImport.of(IndexedRow.class)
                    .sheet(1)
                    .headRows(2)
                    .validate(row -> List.of(new ExcelViolation("name", "业务校验失败"))), batch -> {
                    })));
        assertThat(errors.totalRows()).isEqualTo(2);
        assertThat(errors.rejectedRows()).isEqualTo(2);
        assertThat(errors.errorCount()).isEqualTo(2);
        assertThat(errors.errors()).singleElement().satisfies(error -> {
            assertThat(error.sheetNo()).isZero();
            assertThat(error.rowNumber()).isEqualTo(2);
        });
        assertThat(errors.errorsTruncated()).isTrue();

        var limited = operations(2, 1_000_000, 1, 1, 10, 3);
        var exception = catchThrowableOfType(() -> limited.read(new ByteArrayInputStream(bytes),
                List.of(ExcelSheetImport.of(ExcelImport.of(UserRow.class).sheet(0), batch -> {
                }), ExcelSheetImport.of(ExcelImport.of(IndexedRow.class).sheet(1).headRows(2), batch -> {
                }))), ExcelImportException.class);
        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.LIMIT);
        assertThat(exception.result().totalRows()).isEqualTo(1);
        assertThat(exception.result().processedRows()).isEqualTo(1);
        assertThat(exception).hasMessageContaining("max-import-rows=1");
    }

    @Test
    void multiSheetImportRejectsEmptyAndDuplicateSheetSpecifications() {
        var excel = operations();
        assertThatThrownBy(() -> excel.read(new ByteArrayInputStream(new byte[0]), List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("At least one sheet");
        var same = ExcelImport.of(UserRow.class).sheet(0);
        assertThatThrownBy(
                () -> excel.read(new ByteArrayInputStream(new byte[0]), List.of(ExcelSheetImport.of(same, batch -> {
                }), ExcelSheetImport.of(same, batch -> {
                }))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Duplicate sheet number: 0");
    }

    @Test
    void exportRejectsOversizedPagesLimitsAndPropagatesSourceFailureWithoutClosingOutput() {
        var output = new TrackedOutput();
        var row = new UserRow("a", 1);
        assertThatThrownBy(
                () -> operations().write(output, UserRow.class, "用户", (page, size) -> List.of(row, row, row)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                () -> operations(2, 100_000, 10, 10, 1, 3).write(output, UserRow.class, "用户", List.of(row, row)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> operations().write(output, UserRow.class, "用户", (page, size) -> null))
            .isInstanceOf(NullPointerException.class);
        IllegalStateException failure = new IllegalStateException("query failed");
        assertThatThrownBy(() -> operations().write(output, UserRow.class, "用户", (page, size) -> {
            throw failure;
        })).isSameAs(failure);
        assertThat(output.closed).isFalse();
    }

    @ParameterizedTest
    @EnumSource(ExcelError.Kind.class)
    void failFastStopsAtFirstRejectedRowWithoutFlushingOrChangingOtherImports(ExcelError.Kind kind) throws Exception {
        List<?> invalid = switch (kind) {
            case CONVERSION -> List.of("secret", "not-a-number");
            case VALIDATION -> List.of("", -1);
            case BUSINESS -> List.of("blocked", 1);
        };
        byte[] bytes = book(List.of(List.of("姓名", "年龄"), List.of("a", 1), List.of("b", 2), List.of("c", 3), invalid,
                List.of("e", 5)));
        ExcelRowValidator<UserRow> validator = row -> row.data().getName().equals("blocked")
                ? List.of(new ExcelViolation("name", "用户不可用"), new ExcelViolation("age", "业务条件不满足")) : List.of();
        var base = ExcelImport.of(UserRow.class).validate(validator);
        var specification = base.rowErrorPolicy(ExcelRowErrorPolicy.FAIL_FAST);
        var excel = operations(2, 100_000, 10, 1, 10, 3);
        var input = new TrackedInput(bytes);
        List<UserRow> saved = new ArrayList<>();
        var exception = catchThrowableOfType(() -> excel.read(input, specification, saved::addAll),
                ExcelImportException.class);

        assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.ROW_ERROR);
        assertThat(exception.getCause()).isNull();
        assertThat(exception.result().totalRows()).isEqualTo(4);
        assertThat(exception.result().processedRows()).isEqualTo(2);
        assertThat(exception.result().rejectedRows()).isOne();
        assertThat(exception.result().pendingRows()).isOne();
        long expectedErrors = kind == ExcelError.Kind.CONVERSION ? 1 : 2;
        assertThat(exception.result().errorCount()).isEqualTo(expectedErrors);
        assertThat(exception.result().errorsTruncated()).isEqualTo(expectedErrors > 1);
        assertThat(exception.result().errors()).singleElement().satisfies(error -> {
            assertThat(error.kind()).isEqualTo(kind);
            assertThat(error.rowNumber()).isEqualTo(5);
        });
        assertThat(saved).extracting(UserRow::getName).containsExactly("a", "b");
        assertThat(input.closed).isFalse();

        saved.clear();
        var continued = excel.read(new ByteArrayInputStream(bytes), base, saved::addAll);
        assertThat(continued.totalRows()).isEqualTo(5);
        assertThat(continued.rejectedRows()).isOne();
        assertThat(continued.processedRows()).isEqualTo(4);
        assertThat(continued.pendingRows()).isZero();
        assertThat(saved).extracting(UserRow::getName).containsExactly("a", "b", "c", "e");
    }

    private static byte[] book(List<? extends List<?>> data) throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("用户");
            for (int index = 0; index < data.size(); index++) {
                var row = sheet.createRow(index);
                List<?> values = data.get(index);
                for (int column = 0; column < values.size(); column++) {
                    Object value = values.get(column);
                    if (value instanceof Number number) {
                        row.createCell(column).setCellValue(number.doubleValue());
                    }
                    else {
                        row.createCell(column).setCellValue(value.toString());
                    }
                }
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static byte[] multiSheetBook() throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var users = workbook.createSheet("用户");
            users.createRow(0).createCell(0).setCellValue("姓名");
            users.getRow(0).createCell(1).setCellValue("年龄");
            users.createRow(1).createCell(0).setCellValue("张三");
            users.getRow(1).createCell(1).setCellValue(20);
            var departments = workbook.createSheet("部门");
            departments.createRow(0).createCell(0).setCellValue("组织信息");
            departments.getRow(0).createCell(1).setCellValue("组织信息");
            departments.createRow(1).createCell(0).setCellValue("姓名");
            departments.getRow(1).createCell(1).setCellValue("年龄");
            departments.createRow(2).createCell(0).setCellValue("研发部");
            departments.getRow(2).createCell(1).setCellValue(8);
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static byte[] multiSheetBookWithErrors() throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var users = workbook.createSheet("用户");
            users.createRow(0).createCell(0).setCellValue("姓名");
            users.getRow(0).createCell(1).setCellValue("年龄");
            users.createRow(1).createCell(0).setCellValue("");
            users.getRow(1).createCell(1).setCellValue(20);
            var departments = workbook.createSheet("部门");
            departments.createRow(0).createCell(0).setCellValue("组织信息");
            departments.getRow(0).createCell(1).setCellValue("组织信息");
            departments.createRow(1).createCell(0).setCellValue("姓名");
            departments.getRow(1).createCell(1).setCellValue("年龄");
            departments.createRow(2).createCell(0).setCellValue("研发部");
            departments.getRow(2).createCell(1).setCellValue(8);
            workbook.write(output);
            return output.toByteArray();
        }
    }

    public static class UserRow {

        @ExcelProperty("姓名")
        @NotBlank(message = "姓名不能为空")
        private String name;

        @ExcelProperty("年龄")
        @Min(value = 0, message = "年龄不能小于零")
        private Integer age;

        public UserRow() {
        }

        UserRow(String name, Integer age) {
            this.name = name;
            this.age = age;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getAge() {
            return age;
        }

        public void setAge(Integer age) {
            this.age = age;
        }

    }

    public static class IndexedRow {

        @ExcelProperty(value = "姓名", index = 0)
        private String name;

        @ExcelProperty(value = "年龄", index = 1)
        private Integer age;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getAge() {
            return age;
        }

        public void setAge(Integer age) {
            this.age = age;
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
