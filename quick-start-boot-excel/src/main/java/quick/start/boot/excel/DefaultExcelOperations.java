package quick.start.boot.excel;

import jakarta.validation.Validator;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.List;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.function.Consumer;
import org.apache.fesod.sheet.ExcelReader;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.support.ExcelTypeEnum;
import org.apache.fesod.sheet.write.metadata.WriteSheet;

final class DefaultExcelOperations implements ExcelOperations {

    private final ExcelProperties limits;

    private final Validator validator;

    DefaultExcelOperations(ExcelProperties limits, Validator validator) {
        this.limits = Objects.requireNonNull(limits, "limits");
        this.validator = Objects.requireNonNull(validator, "validator");
    }

    @Override
    public <T> ExcelImportResult read(InputStream input, ExcelImport<T> specification, Consumer<List<T>> batchHandler) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(batchHandler, "batchHandler");
        return read(input, List.of(ExcelSheetImport.of(specification, batchHandler)));
    }

    @Override
    public ExcelImportResult read(InputStream input, List<ExcelSheetImport<?>> sheets) {
        Objects.requireNonNull(input, "input");
        List<ExcelSheetImport<?>> specifications = List.copyOf(sheets);
        if (specifications.isEmpty()) {
            throw new IllegalArgumentException("At least one sheet specification is required");
        }
        Set<Integer> sheetNumbers = new HashSet<>();
        specifications.forEach(sheet -> {
            if (!sheetNumbers.add(sheet.specification().sheetNo())) {
                throw new IllegalArgumentException("Duplicate sheet number: " + sheet.specification().sheetNo());
            }
        });
        var tracker = new ExcelImportTracker(limits);
        var listeners = new ArrayList<ExcelImportListener<?>>();
        var readSheets = new ArrayList<org.apache.fesod.sheet.read.metadata.ReadSheet>();
        for (ExcelSheetImport<?> sheet : specifications) {
            addReadSheet(sheet, tracker, listeners, readSheets);
        }
        var bounded = new LimitedInput(input, limits.maxFileSize().toBytes());
        var builder = FesodSheet.read(bounded).excelType(ExcelTypeEnum.XLSX).autoCloseStream(false);
        try (ExcelReader reader = builder.build()) {
            reader.read(readSheets);
            listeners.forEach(ExcelImportListener::requireFinished);
        }
        catch (RuntimeException exception) {
            if (tracker.failure() != null) {
                throw tracker.failure();
            }
            throw new ExcelImportException(
                    bounded.exceeded ? ExcelImportException.Reason.LIMIT : ExcelImportException.Reason.FORMAT,
                    bounded.exceeded
                            ? "Excel 文件大小超过上限（max-file-size=" + limits.maxFileSize().toBytes() + " bytes），请拆分文件后重试"
                            : "无法读取 XLSX 文件",
                    tracker.result(), exception);
        }
        return tracker.result();
    }

    private <T> void addReadSheet(ExcelSheetImport<T> sheet, ExcelImportTracker tracker,
            List<ExcelImportListener<?>> listeners, List<org.apache.fesod.sheet.read.metadata.ReadSheet> readSheets) {
        ExcelImport<T> specification = sheet.specification();
        var listener = new ExcelImportListener<>(limits, validator, specification, sheet.batchHandler(), tracker);
        var builder = FesodSheet.readSheet(specification.sheetNo())
            .head(specification.rowType())
            .headRowNumber(specification.headRows())
            .registerReadListener(listener);
        specification.converters().forEach(builder::registerConverter);
        readSheets.add(builder.build());
        listeners.add(listener);
    }

    @Override
    public <T> long write(OutputStream output, ExcelExport<T> specification, ExcelPageSource<T> source) {
        Objects.requireNonNull(output, "output");
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(source, "source");
        String sheetName = specification.sheetName();
        long total = 0;
        int sheetNo = 0;
        int sheetRows = 0;
        Set<String> usedNames = new HashSet<>();
        var builder = FesodSheet.write(output, specification.rowType())
            .excelType(ExcelTypeEnum.XLSX)
            .autoCloseStream(false);
        specification.converters().forEach(builder::registerConverter);
        specification.writeHandlers().forEach(builder::registerWriteHandler);
        try (ExcelWriter writer = builder.build()) {
            WriteSheet sheet = sheet(sheetNo, sheetName, usedNames);
            // 即使没有数据也生成包含表头的有效工作簿。
            writer.write(List.of(), sheet);
            for (long page = 0;; page++) {
                List<T> rows = Objects.requireNonNull(source.fetch(page, limits.batchSize()),
                        "Page source returned null");
                if (rows.isEmpty()) {
                    return total;
                }
                if (rows.size() > limits.batchSize()) {
                    throw new IllegalArgumentException("Page source exceeded requested page size");
                }
                if (rows.size() > limits.maxExportRows() - total) {
                    throw new IllegalArgumentException("Excel export row limit exceeded");
                }
                int offset = 0;
                while (offset < rows.size()) {
                    if (sheetRows == limits.rowsPerSheet()) {
                        sheet = sheet(++sheetNo, sheetName, usedNames);
                        sheetRows = 0;
                    }
                    int count = Math.min(rows.size() - offset, limits.rowsPerSheet() - sheetRows);
                    writer.write(rows.subList(offset, offset + count), sheet);
                    sheetRows += count;
                    offset += count;
                }
                total += rows.size();
            }
        }
    }

    private static WriteSheet sheet(int number, String name, Set<String> usedNames) {
        int sequence = number + 1;
        String title;
        do {
            String suffix = sequence == 1 ? "" : "-" + sequence;
            title = name.substring(0, Math.min(name.length(), 31 - suffix.length())) + suffix;
            sequence++;
        }
        while (!usedNames.add(title.toLowerCase(Locale.ROOT)));
        return FesodSheet.writerSheet(number, title).build();
    }

    /** 只限制本次消费字节，不取得调用方流的所有权；跳过也通过 read 计数。 */
    private static final class LimitedInput extends InputStream {

        private final InputStream input;

        private final long maximum;

        private long count;

        private boolean exceeded;

        private LimitedInput(InputStream input, long maximum) {
            this.input = input;
            this.maximum = maximum;
        }

        @Override
        public int read() throws IOException {
            byte[] value = new byte[1];
            return read(value, 0, 1) == -1 ? -1 : value[0] & 0xff;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            if (length == 0) {
                return 0;
            }
            int allowed = (int) Math.min(length, maximum - count);
            int read = input.read(bytes, offset, allowed == 0 ? 1 : allowed);
            if (read > 0) {
                if (count == maximum) {
                    exceeded = true;
                    throw new IOException("Excel input byte limit exceeded");
                }
                count += read;
            }
            return read;
        }

    }

}
