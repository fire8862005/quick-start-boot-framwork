package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import quick.start.boot.excel.DefaultExcelOperationsTest.UserRow;

class ExcelOperationsContractTest {

    private static ValidatorFactory factory;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private ExcelOperations operations(long exportLimit) {
        return new DefaultExcelOperations(
                new ExcelProperties(true, 2, DataSize.ofMegabytes(1), 100, 10, exportLimit, 2), factory.getValidator());
    }

    @Test
    void acceptsAnInferredListOfTypedSheetSpecifications() {
        List<UserRow> saved = new ArrayList<>();
        var sheets = List.of(ExcelSheetImport.of(ExcelImport.of(UserRow.class), saved::addAll));
        var result = operations(10).read(new ByteArrayInputStream(book(1)), sheets);
        assertThat(result.processedRows()).isOne();
        assertThat(saved).extracting(UserRow::getName).containsExactly("user0");
    }

    @Test
    void distinguishesInputFailureFromMalformedWorkbook() {
        var failure = new IOException("storage unavailable");
        var input = new InputStream() {
            @Override
            public int read() throws IOException {
                throw failure;
            }
        };
        assertThatThrownBy(() -> operations(10).read(input, UserRow.class, rows -> {
        })).isInstanceOfSatisfying(ExcelImportException.class, exception -> {
            assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.PROCESSING);
            assertThat(exception).hasCause(failure);
            assertThat(exception.result().totalRows()).isZero();
        });
        assertThatThrownBy(
                () -> operations(10).read(new ByteArrayInputStream(new byte[] { 1, 2 }), UserRow.class, rows -> {
                }))
            .isInstanceOfSatisfying(ExcelImportException.class,
                    exception -> assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.FORMAT));
    }

    @Test
    void processesSheetsInWorkbookOrderAndKeepsEarlierAcknowledgementsOnLaterFailure() {
        List<String> order = new ArrayList<>();
        var failure = new IllegalStateException("later sheet failed");
        var sheets = List.of(ExcelSheetImport.of(ExcelImport.of(UserRow.class).sheet(1), rows -> {
            order.add(rows.get(0).getName());
            throw failure;
        }), ExcelSheetImport.of(ExcelImport.of(UserRow.class).sheet(0), rows -> order.add(rows.get(0).getName())));
        assertThatThrownBy(() -> operations(10).read(new ByteArrayInputStream(book(2)), sheets))
            .isInstanceOfSatisfying(ExcelImportException.class, exception -> {
                assertThat(exception.reason()).isEqualTo(ExcelImportException.Reason.PROCESSING);
                assertThat(exception).hasCause(failure);
                assertThat(exception.result().totalRows()).isEqualTo(2);
                assertThat(exception.result().processedRows()).isOne();
                assertThat(exception.result().pendingRows()).isOne();
            });
        assertThat(order).containsExactly("user0", "user1");
    }

    @Test
    void customImplementationFallsBackOnlyForOneSheet() {
        List<UserRow> saved = new ArrayList<>();
        ExcelOperations custom = new ExcelOperations() {
            @Override
            public <T> ExcelImportResult read(InputStream input, ExcelImport<T> specification,
                    Consumer<List<T>> batchHandler) {
                return operations(10).read(input, specification, batchHandler);
            }

            @Override
            public <T> long write(OutputStream output, ExcelExport<T> specification, ExcelPageSource<T> source) {
                throw new UnsupportedOperationException();
            }
        };
        var sheet = ExcelSheetImport.of(ExcelImport.of(UserRow.class), saved::addAll);
        assertThat(custom.read(new ByteArrayInputStream(book(1)), List.of(sheet)).processedRows()).isOne();
        assertThat(saved).hasSize(1);
        assertThatThrownBy(() -> custom.read(InputStream.nullInputStream(), List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> custom.read(InputStream.nullInputStream(), List.of(sheet, sheet)))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void allowsExactlyTheExportLimitAcrossPagesAndRejectsTheNextRow() {
        var row = new UserRow("user", 20);
        assertThat(operations(3).write(new ByteArrayOutputStream(), UserRow.class, "users", List.of(row, row, row)))
            .isEqualTo(3);
        assertThatThrownBy(() -> operations(3).write(new ByteArrayOutputStream(), UserRow.class, "users",
                List.of(row, row, row, row)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("row limit");
    }

    @Test
    void rejectsImpossibleResultStatisticsWithoutOverflow() {
        long[][] invalid = { { -1, 0, 0, 0 }, { 1, -1, 0, 0 }, { 1, 0, -1, 0 }, { 1, 0, 0, -1 }, { 1, 2, 0, 0 },
                { 1, 1, 1, 1 }, { Long.MAX_VALUE, Long.MAX_VALUE, 1, 1 } };
        for (long[] counts : invalid) {
            assertThatThrownBy(() -> new ExcelImportResult(counts[0], counts[1], counts[2], counts[3], List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        }
        var error = new ExcelError(0, "users", 2, 1, "name", ExcelError.Kind.BUSINESS, "invalid");
        assertThatThrownBy(() -> new ExcelImportResult(1, 0, 1, 0, List.of(error)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ExcelImportResult(Long.MAX_VALUE, Long.MAX_VALUE - 1, 1, 1, List.of(error)).pendingRows())
            .isZero();
        assertThat(new ExcelImportResult(2, 1, 0, 0, List.of()).pendingRows()).isOne();
    }

    private byte[] book(int sheets) {
        var output = new ByteArrayOutputStream();
        try (var writer = FesodSheet.write(output, UserRow.class).autoCloseStream(false).build()) {
            for (int index = 0; index < sheets; index++) {
                writer.write(List.of(new UserRow("user" + index, 20)),
                        FesodSheet.writerSheet(index, "sheet" + index).build());
            }
        }
        return output.toByteArray();
    }

}
