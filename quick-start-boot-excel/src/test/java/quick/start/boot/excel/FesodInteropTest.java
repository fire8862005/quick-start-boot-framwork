package quick.start.boot.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.converters.WriteConverterContext;
import org.apache.fesod.sheet.metadata.data.WriteCellData;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class FesodInteropTest {

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class, ExcelAutoConfiguration.class));
    }

    @Test
    void fillsExistingTemplateUsingTransitiveFesodDependencyAndKeepsStyleAndFormula() {
        runner().run(context -> {
            byte[] template;
            try (var workbook = new XSSFWorkbook(); var bytes = new ByteArrayOutputStream()) {
                var sheet = workbook.createSheet("报表");
                var title = sheet.createRow(0).createCell(0);
                title.setCellValue("{title}");
                var style = workbook.createCellStyle();
                style.setBorderBottom(BorderStyle.THICK);
                title.setCellStyle(style);
                sheet.createRow(1).createCell(0).setCellValue("{.name}");
                sheet.createRow(2).createCell(1).setCellFormula("1+2");
                workbook.write(bytes);
                template = bytes.toByteArray();
            }
            var output = new TrackedOutput();
            try (var input = new ByteArrayInputStream(template);
                    var writer = FesodSheet.write(output).withTemplate(input).autoCloseStream(false).build()) {
                var sheet = FesodSheet.writerSheet(0, "报表").build();
                writer.fill(Map.of("title", "月度报表"), sheet);
                writer.fill(List.of(Map.of("name", "张三"), Map.of("name", "李四")), sheet);
            }
            assertThat(output.closed).isFalse();
            try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(output.toByteArray()))) {
                var sheet = workbook.getSheetAt(0);
                assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("月度报表");
                assertThat(sheet.getRow(0).getCell(0).getCellStyle().getBorderBottom()).isEqualTo(BorderStyle.THICK);
                assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("张三");
                assertThat(sheet.getRow(2).getCell(0).getStringCellValue()).isEqualTo("李四");
                assertThat(sheet.getRow(2).getCell(1).getCellFormula()).isEqualTo("1+2");
            }
        });
    }

    @Test
    void supportsDynamicHeadsConvertersAndWriteHandlersWithoutLeakingBuilderState() {
        runner().run(context -> {
            AtomicInteger sheetsCreated = new AtomicInteger();
            var custom = FesodSheet.write()
                .autoCloseStream(false)
                .head(List.of(List.of("业务列")))
                .registerConverter(new PrefixConverter())
                .registerWriteHandler(new org.apache.fesod.sheet.write.handler.SheetWriteHandler() {
                    @Override
                    public void afterSheetCreate(
                            org.apache.fesod.sheet.write.metadata.holder.WriteWorkbookHolder workbook,
                            org.apache.fesod.sheet.write.metadata.holder.WriteSheetHolder sheet) {
                        sheet.getSheet().createFreezePane(0, 1);
                        sheetsCreated.incrementAndGet();
                    }
                });
            var plain = FesodSheet.write().autoCloseStream(false).head(List.of(List.of("普通列")));
            var first = new ByteArrayOutputStream();
            var second = new ByteArrayOutputStream();
            custom.file(first).sheet("自定义").doWrite(List.of(List.of("a")));
            plain.file(second).sheet("普通").doWrite(List.of(List.of("b")));
            assertThat(sheetsCreated).hasValue(1);
            try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(first.toByteArray()))) {
                var sheet = workbook.getSheetAt(0);
                assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("业务-a");
                assertThat(sheet.getPaneInformation().isFreezePane()).isTrue();
            }
            try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(second.toByteArray()))) {
                assertThat(workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue()).isEqualTo("b");
                assertThat(workbook.getSheetAt(0).getPaneInformation()).isNull();
            }
        });
    }

    @Test
    void composesDifferentSheetModelsAndTablesWithNativeReaderAndWriter() {
        runner().run(context -> {
            var output = new ByteArrayOutputStream();
            try (var writer = FesodSheet.write(output).autoCloseStream(false).build()) {
                writer.write(List.of(List.of("张三", 20)),
                        FesodSheet.writerSheet(0, "用户").head(List.of(List.of("姓名"), List.of("年龄"))).build());
                writer.write(List.of(List.of("合同")), FesodSheet.writerSheet(1, "附件").needHead(false).build(),
                        FesodSheet.writerTable(0).head(List.of(List.of("文件名"))).needHead(true).build());
            }
            List<Map<Integer, String>> users = new ArrayList<>();
            List<Map<Integer, String>> files = new ArrayList<>();
            var input = new TrackedInput(output.toByteArray());
            try (var reader = FesodSheet.read().file(input).autoCloseStream(false).build()) {
                reader.read(FesodSheet.readSheet(0).registerReadListener(collect(users)).build(),
                        FesodSheet.readSheet(1).registerReadListener(collect(files)).build());
            }
            assertThat(users).hasSize(1);
            assertThat(users.get(0).get(0)).isEqualTo("张三");
            assertThat(files).containsExactly(Map.of(0, "合同"));
            assertThat(input.closed).isFalse();
        });
    }

    @Test
    void nativePathKeepsNativeExceptionsStreamDefaultsAndDoesNotApplyUnifiedLimitsOrValidation() {
        runner()
            .withPropertyValues("quick.start.boot.excel.max-import-rows=1", "quick.start.boot.excel.max-export-rows=1",
                    "quick.start.boot.excel.max-file-size=1B", "quick.start.boot.excel.rows-per-sheet=1")
            .run(context -> {
                var excel = context.getBean(ExcelOperations.class);
                var output = new TrackedOutput();
                // 字段违反 @NotBlank / @Min；原生入口不安装组件的校验监听器。
                var rows = List.of(new DefaultExcelOperationsTest.UserRow("", -1),
                        new DefaultExcelOperationsTest.UserRow("", -2));
                FesodSheet.write(output, DefaultExcelOperationsTest.UserRow.class).sheet("用户").doWrite(rows);
                assertThat(output.closed).isTrue();
                List<DefaultExcelOperationsTest.UserRow> parsed = new ArrayList<>();
                var input = new TrackedInput(output.toByteArray());
                FesodSheet.read(input, DefaultExcelOperationsTest.UserRow.class, collect(parsed)).sheet().doRead();
                assertThat(parsed).hasSize(2);
                assertThat(input.closed).isTrue();
                IllegalStateException failure = new IllegalStateException("业务监听器失败");
                assertThatThrownBy(() -> FesodSheet
                    .read(new ByteArrayInputStream(output.toByteArray()), DefaultExcelOperationsTest.UserRow.class,
                            new ReadListener<DefaultExcelOperationsTest.UserRow>() {
                                @Override
                                public void invoke(DefaultExcelOperationsTest.UserRow row, AnalysisContext analysis) {
                                    throw failure;
                                }

                                @Override
                                public void doAfterAllAnalysed(AnalysisContext analysis) {
                                }
                            })
                    .sheet()
                    .doRead()).isSameAs(failure);
                // 同一 Bean 的统一路径仍执行其原有资源限制。
                assertThatThrownBy(() -> excel.read(new ByteArrayInputStream(output.toByteArray()),
                        DefaultExcelOperationsTest.UserRow.class, batch -> {
                        }))
                    .isInstanceOf(ExcelImportException.class);
            });
    }

    private static <T> ReadListener<T> collect(List<T> rows) {
        return new ReadListener<>() {
            @Override
            public void invoke(T row, AnalysisContext context) {
                rows.add(row);
            }

            @Override
            public void doAfterAllAnalysed(AnalysisContext context) {
            }
        };
    }

    private static final class PrefixConverter implements Converter<String> {

        @Override
        public Class<?> supportJavaTypeKey() {
            return String.class;
        }

        @Override
        public org.apache.fesod.sheet.enums.CellDataTypeEnum supportExcelTypeKey() {
            // XLSX 写出按 Java 类型匹配；null 表示由转换器决定目标单元格类型。
            return null;
        }

        @Override
        public WriteCellData<?> convertToExcelData(WriteConverterContext<String> context) {
            return new WriteCellData<>("业务-" + context.getValue());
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
