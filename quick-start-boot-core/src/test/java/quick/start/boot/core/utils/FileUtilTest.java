package quick.start.boot.core.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class FileUtilTest {

    private Path tempDir;

    @BeforeEach
    void setup() throws Exception {
        tempDir = Files.createTempDirectory("fileutil-");
    }

    @AfterEach
    void cleanup() throws Exception {
        if (tempDir != null) {
            Files.walk(tempDir)
                    .sorted(Comparator.reverseOrder())
                    .forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignore) {} });
        }
    }

    // ============== 基础用例：分割 ==============
    @Test
    void splitLargeLog_shouldCreateParts() throws Exception {
        Path logFile = tempDir.resolve("app.log");
        byte[] content = "x".repeat(250).getBytes(StandardCharsets.UTF_8); // 250B
        Files.write(logFile, content);

        // 使用按字节分割，分片大小为60B，默认 alignOnNewline=true
        FileUtil util = new FileUtil(new FileUtil.Options().partSizeBytes(60).verbose(true));
        util.splitLargeLog(logFile.toFile(), 60L);

        // 获取生成的分片文件
        List<Path> parts = Files.list(tempDir)
                .filter(p -> p.getFileName().toString().startsWith("app.log.part"))
                .sorted()
                .toList();

        assertThat(tempDir.resolve("app.log.part01")).exists();
        assertThat(tempDir.resolve("app.log.part02")).exists();
        assertThat(tempDir.resolve("app.log.part03")).exists();
        // 断言生成了多个分片
        assertThat(parts.size()).isGreaterThan(1);

        // 将所有分片合并为一个字符串，检查是否与原始内容相同
        StringBuilder merged = new StringBuilder();
        for (Path p : parts) merged.append(Files.readString(p, StandardCharsets.UTF_8));
        assertThat(merged.toString()).isEqualTo("x".repeat(250));  // 确保分割后的内容一致
    }





    // ============== 基础用例：压缩 ==============
    @Test
    void compressOldLogs_shouldGzipAndRemoveSource() throws Exception {
        Path logFile = tempDir.resolve("old.log");
        Files.writeString(logFile, "hello world");
        logFile.toFile().setLastModified(System.currentTimeMillis() - 10L * 24 * 3600 * 1000);

        FileUtil util = new FileUtil(new FileUtil.Options().compressDaysAgo(7).verbose(true));
        util.compressOldLogs(tempDir.toFile());

        Path gz = tempDir.resolve("old.log.gz");
        assertThat(gz).exists();
        assertThat(logFile).doesNotExist();

        // 解压检查内容
        try (InputStream in = new GZIPInputStream(Files.newInputStream(gz))) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(text).isEqualTo("hello world");
        }
    }

    // ============== 基础用例：清理 ==============
    @Test
    void cleanLargeLogs_shouldKeepOnlyLatest3() throws Exception {
        for (int i = 1; i <= 5; i++) {
            Path f = tempDir.resolve("app." + i + ".log");
            Files.writeString(f, "dummy");
            f.toFile().setLastModified(System.currentTimeMillis() + i * 1000); // 越大越新
        }

        FileUtil util = new FileUtil(new FileUtil.Options()
                .largeThresholdBytes(1)
                .keepLatest(3)
                .verbose(true));

        util.cleanLargeLogs(tempDir.toFile());

        List<String> remaining = Files.list(tempDir)
                .map(p -> p.getFileName().toString())
                .toList();

        assertThat(remaining).containsExactlyInAnyOrder("app.3.log", "app.4.log", "app.5.log");
    }

    // ============== 参数化：压缩 gzWithDate × parallelism ==============
    @ParameterizedTest
    @MethodSource("gzipCases")
    void compressOldLogs_gzWithDate_and_parallelism(boolean gzWithDate, int parallelism) throws Exception {
        Path a = tempDir.resolve("oldA.log");
        Path b = tempDir.resolve("oldB.log");
        Files.writeString(a, "AAA");
        Files.writeString(b, "BBB");
        long old = System.currentTimeMillis() - 10L * 24 * 3600 * 1000;
        a.toFile().setLastModified(old);
        b.toFile().setLastModified(old);

        FileUtil.Options opt = new FileUtil.Options()
                .compressDaysAgo(7)
                .gzWithDate(gzWithDate)
                .parallelism(parallelism)
                .verbose(true);

        new FileUtil(opt).compressOldLogs(tempDir.toFile());

        if (gzWithDate) {
            String date = new SimpleDateFormat("yyyyMMdd").format(new Date());
            assertThat(tempDir.resolve("oldA.log." + date + ".gz")).exists();
            assertThat(tempDir.resolve("oldB.log." + date + ".gz")).exists();
        } else {
            assertThat(tempDir.resolve("oldA.log.gz")).exists();
            assertThat(tempDir.resolve("oldB.log.gz")).exists();
        }
        assertThat(a).doesNotExist();
        assertThat(b).doesNotExist();
    }

    static Stream<Arguments> gzipCases() {
        return Stream.of(
                Arguments.of(false, 1),
                Arguments.of(true, 1),
                Arguments.of(false, 2),
                Arguments.of(true, 4)
        );
    }

    // ============== 参数化：清理 groupByPrefix × keepLatest ==============
    @ParameterizedTest
    @MethodSource("cleanCases")
    void cleanLargeLogs_groupByPrefix_and_keepLatest(boolean groupByPrefix, int keepLatest) throws Exception {
        for (int i = 1; i <= 5; i++) {
            Path app = tempDir.resolve("app." + i + ".log");
            Files.writeString(app, "x");
            app.toFile().setLastModified(1_000_000L + i);
            Path job = tempDir.resolve("job." + i + ".log");
            Files.writeString(job, "y");
            job.toFile().setLastModified(2_000_000L + i);
        }

        FileUtil.Options opt = new FileUtil.Options()
                .groupByPrefix(groupByPrefix)
                .keepLatest(keepLatest)
                .largeThresholdBytes(1)
                .verbose(true);

        new FileUtil(opt).cleanLargeLogs(tempDir.toFile());

        List<String> remains = Files.list(tempDir)
                .map(p -> p.getFileName().toString())
                .sorted()
                .toList();

        if (groupByPrefix) {
            assertThat(remains.stream().filter(n -> n.startsWith("app.")))
                    .hasSize(Math.min(keepLatest, 5));
            assertThat(remains.stream().filter(n -> n.startsWith("job.")))
                    .hasSize(Math.min(keepLatest, 5));
        } else {
            assertThat(remains).hasSize(Math.min(keepLatest, 10));
        }
    }

    static Stream<Arguments> cleanCases() {
        return Stream.of(
                Arguments.of(true, 3),
                Arguments.of(true, 1),
                Arguments.of(false, 3),
                Arguments.of(false, 7)
        );
    }

    // ============== 参数化：dryRun 不应修改任何东西 ==============
    @ParameterizedTest
    @MethodSource("dryRunOps")
    void dryRun_shouldNotChangeAnything(String op) throws Exception {
        Path log = tempDir.resolve("test.log");
        Files.writeString(log, "hello\nworld\n");
        log.toFile().setLastModified(System.currentTimeMillis() - 10L * 24 * 3600 * 1000);

        FileUtil util = new FileUtil(new FileUtil.Options()
                .dryRun(true)
                .verbose(true)
                .partSizeBytes(5)
                .compressDaysAgo(7)
                .largeThresholdBytes(1)
                .keepLatest(1));

        switch (op) {
            case "split" -> util.splitLargeLog(log.toFile(), 5);
            case "compress" -> util.compressOldLogs(tempDir.toFile());
            case "clean" -> util.cleanLargeLogs(tempDir.toFile());
            default -> throw new IllegalArgumentException(op);
        }

        // 不应出现 .partXX
        assertThat(Files.list(tempDir)
                .anyMatch(p -> p.getFileName().toString().contains(".part"))).isFalse();
        // 不应出现 .gz
        assertThat(Files.list(tempDir)
                .anyMatch(p -> p.getFileName().toString().endsWith(".gz"))).isFalse();
        // 源文件仍在
        assertThat(log).exists();
    }

    static Stream<Arguments> dryRunOps() {
        return Stream.of(
                Arguments.of("split"),
                Arguments.of("compress"),
                Arguments.of("clean")
        );
    }

    // ============== 参数化：split 按行对齐 ==============
    @ParameterizedTest
    @MethodSource("splitCases")
    void splitLargeLog_noAlignOnNewline_shouldSplitByExactBytes() throws Exception {
        Path logFile = tempDir.resolve("app.log");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            sb.append("line").append(String.format("%02d", i)).append("XXXX\n");
        }
        String originalContent = sb.toString();
        Files.writeString(logFile, originalContent, StandardCharsets.UTF_8);

        // 测试禁用换行对齐
        FileUtil util = new FileUtil(new FileUtil.Options()
                .partSizeBytes(60)
                .alignOnNewline(false)
                .verbose(true));

        util.splitLargeLog(logFile.toFile(), 60L);

        // 获取生成的分片文件
        List<Path> parts = Files.list(tempDir)
                .filter(p -> p.getFileName().toString().startsWith("app.log.part"))
                .sorted()
                .toList();

        // 验证分片大小严格按60字节分割（除了最后一个）
        for (int i = 0; i < parts.size() - 1; i++) {
            long size = Files.size(parts.get(i));
            assertThat(size).isEqualTo(60L);
        }

        // 验证内容完整性
        StringBuilder merged = new StringBuilder();
        for (Path p : parts) {
            merged.append(Files.readString(p, StandardCharsets.UTF_8));
        }
        assertThat(merged.toString()).isEqualTo(originalContent);
    }


    static Stream<Arguments> splitCases() {
        return Stream.of(Arguments.of(true), Arguments.of(false));
    }

    // ============== 额外：压缩内容完整性（gzWithDate = true） ==============
    @Test
    void compressOldLogs_contentIntegrity_withDate() throws Exception {
        Path log = tempDir.resolve("old.log");
        String text = "The quick brown fox jumps over the lazy dog.";
        Files.writeString(log, text, StandardCharsets.UTF_8);
        log.toFile().setLastModified(System.currentTimeMillis() - 9L * 24 * 3600 * 1000);

        FileUtil util = new FileUtil(new FileUtil.Options()
                .compressDaysAgo(7)
                .gzWithDate(true)
                .verbose(true));

        util.compressOldLogs(tempDir.toFile());

        String date = new SimpleDateFormat("yyyyMMdd").format(new Date());
        Path gz = tempDir.resolve("old.log." + date + ".gz");
        assertThat(gz).exists();
        assertThat(log).doesNotExist();

        try (InputStream in = new GZIPInputStream(Files.newInputStream(gz))) {
            String s = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(s).isEqualTo(text);
        }
    }
}

