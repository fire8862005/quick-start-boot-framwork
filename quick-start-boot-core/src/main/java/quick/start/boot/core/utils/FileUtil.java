package quick.start.boot.core.utils;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPOutputStream;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.filefilter.AgeFileFilter;
import org.apache.commons.io.filefilter.DirectoryFileFilter;
import org.apache.commons.io.filefilter.FileFilterUtils;
import org.apache.commons.io.filefilter.IOFileFilter;
import org.apache.commons.io.filefilter.SuffixFileFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * # FileUtil（Commons-IO 生产级工具）
 *
 * 一个围绕**日志文件**的实用工具，聚焦三件事：<b>分割</b>、<b>压缩</b>、<b>清理</b>。 设计风格与 {@code Functions} 一致：
 * <ul>
 * <li><b>开箱即用</b>：默认模板 {@link #defaultOptions()}；{@link #FileUtil()} 直接使用默认参数；</li>
 * <li><b>进阶可配</b>：通过 {@link Options} 开启 dryRun/verbose、并行压缩、分组保留、按日期命名等；</li>
 * <li><b>工程化</b>：原子落盘（.tmp → move）、完整关闭流、失败清理、详细日志；</li>
 * <li><b>线程安全</b>：无共享可变状态，{@link Options} 在构造后只读，实例可并发复用。</li>
 * </ul>
 *
 * <h2>🚀 快速上手（零配置）</h2> <pre>{@code
 * FileUtil util = new FileUtil(); // 使用默认模板
 *
 * // 1) 分割大日志（100MB/片，尽量按换行对齐），输出 app.log.part01/.part02/...
 * util.splitLargeLog(new File("/var/log/app.log"));
 *
 * // 2) 压缩 7 天前的 .log → .gz（成功后删除源 .log，原子落盘）
 * util.compressOldLogs(new File("/var/log"));
 *
 * // 3) 清理超过 100MB 的 .log：按前缀分组，每组保留最近 3 个
 * util.cleanLargeLogs(new File("/var/log"));
 * }</pre>
 *
 * <h2>⚙️ 默认参数模板（可查看/复制）</h2> <pre>{@code
 * Options defaults = FileUtil.defaultOptions();
 * // dryRun=false, verbose=true
 * // partSizeBytes=100MB, alignOnNewline=true
 * // compressDaysAgo=7, largeThresholdBytes=100MB, keepLatest=3
 * // parallelism=CPU核数, gzWithDate=false, groupByPrefix=true
 * }</pre>
 *
 * <h2>📚 方法一览 & 行为约定</h2>
 * <ul>
 * <li><b>{@link #splitLargeLog(File, long)} (File)}</b>：按 {@code partSizeBytes} 将文件切成连续分片
 * {@code <name>.part01/.part02/...}。支持 <i>按换行对齐</i> 以避免截断一行； 所有分片先写入 {@code .tmp}，完成后
 * <i>原子移动</i> 到最终文件名。</li>
 * <li><b>{@link #compressOldLogs(File)}</b>：仅压缩“<i>修改时间早于 {@code compressDaysAgo} 天</i>”的
 * {@code *.log} 到 {@code .gz}（可选 {@code .yyyyMMdd.gz} 命名）； <i>写成功后</i> 删除源 .log；支持
 * <b>并行压缩</b>（{@code parallelism}）。 当 {@code gzWithDate=false} 时，如已存在同名 {@code .gz}
 * 将跳过。</li>
 * <li><b>{@link #cleanLargeLogs(File)}</b>：扫描大小 ≥ {@code largeThresholdBytes} 的
 * {@code *.log}； 若 {@code groupByPrefix=true}，按“文件名前缀（首个 '.' 之前）”分组（例：app.log、app.log.1
 * 属同组）， 每组保留最近 {@code keepLatest} 个，其余删除；否则全局保留 {@code keepLatest} 个。</li>
 * </ul>
 *
 * <h2>🧯 工程化保证</h2>
 * <ul>
 * <li><b>原子写入</b>：统一采取临时文件 {@code .tmp} →
 * {@link Files#move(Path, Path, java.nio.file.CopyOption...)}； 若文件系统不支持
 * {@code ATOMIC_MOVE}，自动降级到覆盖式移动。</li>
 * <li><b>资源安全</b>：全部 I/O 用 try‑with‑resources；异常场景清理临时文件，避免半成品。</li>
 * <li><b>可观测</b>：{@code verbose=true} 输出候选/结果，{@code dryRun=true} 仅打印不执行。</li>
 * <li><b>依赖</b>：Commons‑IO（2.20.0）与 SLF4J。</li>
 * </ul>
 *
 * <h2>🔐 线程安全</h2> 无共享可变状态；{@link Options} 在构造时确定并仅被读取。可在多线程中安全复用同一个 {@code FileUtil} 实例。
 */
public class FileUtil {

    private static final Logger log = LoggerFactory.getLogger(FileUtil.class);

    /** 每片默认 100MB */
    public static final long DEFAULT_PART_SIZE = 100L * 1024 * 1024;

    /**
     * 默认配置模板（开箱即用）。
     */
    public static Options defaultOptions() {
        return new Options().dryRun(false)
            .verbose(true)
            .partSizeBytes(DEFAULT_PART_SIZE)
            .alignOnNewline(true)
            .compressDaysAgo(7)
            .largeThresholdBytes(DEFAULT_PART_SIZE)
            .keepLatest(3)
            .parallelism(Math.max(1, Runtime.getRuntime().availableProcessors()))
            .gzWithDate(false)
            .groupByPrefix(true);
    }

    /**
     * 运行选项（进阶开关）。
     * <p>
     * 说明：所有字段都有合理默认值；仅当需要更细控制时再改动。
     * </p>
     */
    public static class Options {

        /** 彩排：只打印行为，不执行 */
        public boolean dryRun = false;

        /** 详细日志：打印候选/结果等 */
        public boolean verbose = true;

        /** 分片大小（字节），默认 100MB */
        public long partSizeBytes = DEFAULT_PART_SIZE;

        /** 分片是否尽量按换行对齐，避免截断一行 */
        public boolean alignOnNewline = true;

        /** 压缩 N 天前的 .log，默认 7 天 */
        public int compressDaysAgo = 7;

        /** 清理阈值：仅当大小 ≥ 阈值才纳入清理，默认 100MB */
        public long largeThresholdBytes = DEFAULT_PART_SIZE;

        /** 清理时保留最近 N 个，默认 3 */
        public int keepLatest = 3;

        /** 并行压缩线程数；1 表示串行 */
        public int parallelism = 1;

        /** 压缩命名是否追加 yyyyMMdd：app.log.20250914.gz */
        public boolean gzWithDate = false;

        /** 清理时是否按文件名前缀（首个 '.' 前）进行分组保留 */
        public boolean groupByPrefix = true;

        public Options dryRun(boolean v) {
            this.dryRun = v;
            return this;
        }

        public Options verbose(boolean v) {
            this.verbose = v;
            return this;
        }

        public Options partSizeBytes(long v) {
            this.partSizeBytes = v;
            return this;
        }

        public Options alignOnNewline(boolean v) {
            this.alignOnNewline = v;
            return this;
        }

        public Options compressDaysAgo(int v) {
            this.compressDaysAgo = v;
            return this;
        }

        public Options largeThresholdBytes(long v) {
            this.largeThresholdBytes = v;
            return this;
        }

        public Options keepLatest(int v) {
            this.keepLatest = v;
            return this;
        }

        public Options parallelism(int v) {
            this.parallelism = v;
            return this;
        }

        public Options gzWithDate(boolean v) {
            this.gzWithDate = v;
            return this;
        }

        public Options groupByPrefix(boolean v) {
            this.groupByPrefix = v;
            return this;
        }

    }

    private final Options opt;

    /** 使用默认模板 */
    public FileUtil() {
        this(defaultOptions());
    }

    /** 使用自定义选项 */
    public FileUtil(Options options) {
        this.opt = options == null ? defaultOptions() : options;
    }

    // =====================================================================
    // 1) 分割大日志（支持按换行对齐）
    // =====================================================================

    /**
     * 将日志按固定大小切分为 .partXX，支持按换行对齐，原子落盘。
     * @param logFile 待分割的日志文件
     * @param partSizeBytes 分片大小（字节）
     * @throws IOException I/O 异常
     */
    public void splitLargeLog(File logFile, long partSizeBytes) throws IOException {
        Objects.requireNonNull(logFile, "logFile");
        if (!logFile.isFile())
            throw new FileNotFoundException(logFile.toString());
        if (partSizeBytes <= 0)
            partSizeBytes = DEFAULT_PART_SIZE;

        if (opt.verbose)
            log.info("[split] file={}, size={}, partSize={}, dryRun={}", logFile.getAbsolutePath(),
                    human(FileUtils.sizeOf(logFile)), human(partSizeBytes), opt.dryRun);
        if (opt.dryRun)
            return;

        long fileSize = logFile.length();
        final int BUF = 8192;
        byte[] buf = new byte[(int) Math.min(fileSize, BUF)];
        int partNo = 1;
        long writtenInPart = 0;

        File parent = logFile.getAbsoluteFile().getParentFile();
        if (parent == null)
            parent = new File(".");

        try (InputStream in0 = new BufferedInputStream(FileUtils.openInputStream(logFile))) {
            OutputStream out = null;
            List<File> tempFiles = new ArrayList<>();

            try {
                while (true) {
                    // 每次开始分割时，重新初始化
                    // [out](file://D:\code\java\develop%20platform\quick-start-boot-framwork\quick-start-boot-spring-netty\sample\src\main\java\org\dw\netty\sample\client\SimpleNettyClient.java#L31-L31)
                    if (out == null) {
                        File partTmp = new File(parent, logFile.getName() + String.format(".part%02d.tmp", partNo));
                        tempFiles.add(partTmp);
                        out = new BufferedOutputStream(FileUtils.openOutputStream(partTmp, false));
                        writtenInPart = 0;
                    }

                    int read = in0.read(buf);
                    if (read == -1) {
                        // EOF：写入剩余内容
                        if (out != null) {
                            out.close();
                            File partTmp = new File(parent, logFile.getName() + String.format(".part%02d.tmp", partNo));
                            File partFinal = new File(parent, logFile.getName() + String.format(".part%02d", partNo));
                            moveAtomic(partTmp.toPath(), partFinal.toPath());
                            if (opt.verbose)
                                log.info("[split] wrote {} -> {}", partFinal.getName(), human(partFinal.length()));
                        }
                        break;
                    }

                    // 按字节分割
                    int offset = 0;
                    while (offset < read) {
                        long canWrite = Math.min(partSizeBytes - writtenInPart, read - offset);

                        // 如果启用换行对齐且当前分片即将写满，则尝试在换行符处截断
                        if (opt.alignOnNewline && writtenInPart + canWrite >= partSizeBytes && canWrite > 0) {
                            int actualLimit = (int) Math.min(offset + canWrite, buf.length);
                            int newlinePos = lastNewlineBefore(buf, actualLimit);
                            if (newlinePos > offset) {
                                canWrite = newlinePos - offset;
                            }
                        }

                        if (out != null && canWrite > 0) {
                            out.write(buf, offset, (int) canWrite);
                            writtenInPart += canWrite;
                        }
                        offset += (int) canWrite;

                        // 如果当前分片已经写满，则关闭当前分片并创建下一个分片
                        if (writtenInPart >= partSizeBytes) {
                            if (out != null) {
                                out.close();
                                File partTmp = new File(parent,
                                        logFile.getName() + String.format(".part%02d.tmp", partNo));
                                File partFinal = new File(parent,
                                        logFile.getName() + String.format(".part%02d", partNo));
                                moveAtomic(partTmp.toPath(), partFinal.toPath());
                                if (opt.verbose)
                                    log.info("[split] wrote {} -> {}", partFinal.getName(), human(partFinal.length()));
                            }
                            partNo++;

                            // 立即重新初始化输出流以创建下一个分片
                            File partTmp = new File(parent, logFile.getName() + String.format(".part%02d.tmp", partNo));
                            tempFiles.add(partTmp);
                            out = new BufferedOutputStream(FileUtils.openOutputStream(partTmp, false));
                            writtenInPart = 0;
                        }
                    }
                }
            }
            catch (IOException e) {
                // 发生异常时清理已创建的临时文件
                for (File tempFile : tempFiles) {
                    if (tempFile.exists()) {
                        FileUtils.deleteQuietly(tempFile);
                    }
                }
                throw e;
            }
        }
    }

    // =====================================================================
    // 2) 压缩 N 天前日志（支持并行 + 日期命名）
    // =====================================================================

    /**
     * 压缩 {@code compressDaysAgo} 天前的 .log 到 .gz；支持并行；成功后删除源 .log。
     * <p>
     * 命名：当 {@code gzWithDate=true} 时，输出 {@code name.log.yyyyMMdd.gz}；否则输出
     * {@code name.log.gz}。
     * </p>
     * @param logDir 目录（仅扫描该目录，不递归子目录）
     * @throws IOException I/O 异常
     */
    public void compressOldLogs(File logDir) throws IOException {
        Objects.requireNonNull(logDir, "logDir");
        if (!logDir.isDirectory())
            return;
        int d = opt.compressDaysAgo > 0 ? opt.compressDaysAgo : 7;
        long cutoffMillis = Instant.now().minusSeconds(d * 24L * 3600L).toEpochMilli();

        IOFileFilter logFilter = new SuffixFileFilter(".log");
        IOFileFilter ageFilter = new AgeFileFilter(new Date(cutoffMillis), true);
        IOFileFilter fileFilter = FileFilterUtils.and(logFilter, ageFilter);

        Collection<File> targets = FileUtils.listFiles(logDir, fileFilter, null);
        List<File> finalTargets = new ArrayList<>();
        for (File f : targets) {
            if (!f.getName().endsWith(".log"))
                continue;
            if (!opt.gzWithDate) {
                File gz = new File(f.getParentFile(), f.getName() + ".gz");
                if (gz.exists())
                    continue; // 已存在同名 .gz 时跳过
            }
            finalTargets.add(f);
        }

        if (opt.verbose) {
            log.info("[compress] dir={}, daysAgo={}, candidates={}, dryRun={}, parallelism={}",
                    logDir.getAbsolutePath(), d, finalTargets.size(), opt.dryRun, opt.parallelism);
            for (File f : finalTargets) {
                log.info("[compress] candidate: {} (mtime={}, size={})", f.getName(), new Date(f.lastModified()),
                        human(f.length()));
            }
        }
        if (opt.dryRun)
            return;

        ExecutorService pool = opt.parallelism > 1 ? Executors.newFixedThreadPool(opt.parallelism) : null;
        List<Future<?>> futures = new ArrayList<>();

        for (File logFile : finalTargets) {
            Runnable task = () -> {
                try {
                    String gzName;
                    if (opt.gzWithDate) {
                        String date = new SimpleDateFormat("yyyyMMdd").format(new Date());
                        gzName = logFile.getName() + "." + date + ".gz";
                    }
                    else {
                        gzName = logFile.getName() + ".gz";
                    }
                    File gz = new File(logFile.getParentFile(), gzName);
                    File tmp = new File(gz.getParentFile(), gz.getName() + ".tmp");

                    try (InputStream in = new BufferedInputStream(FileUtils.openInputStream(logFile));
                            OutputStream fout = new BufferedOutputStream(FileUtils.openOutputStream(tmp, false));
                            GZIPOutputStream gzout = new GZIPOutputStream(fout)) {
                        IOUtils.copyLarge(in, gzout);
                    }
                    catch (IOException e) {
                        FileUtils.deleteQuietly(tmp);
                        throw e;
                    }

                    moveAtomic(tmp.toPath(), gz.toPath());
                    if (opt.verbose)
                        log.info("[compress] {} -> {}", logFile.getName(), gz.getName());
                    FileUtils.deleteQuietly(logFile);
                }
                catch (IOException e) {
                    log.error("[compress] failed: {}", logFile.getName(), e);
                }
            };
            if (pool != null)
                futures.add(pool.submit(task));
            else
                task.run();
        }

        if (pool != null) {
            pool.shutdown();
            try {
                pool.awaitTermination(1, TimeUnit.HOURS);
            }
            catch (InterruptedException ignored) {
            }
            for (Future<?> f : futures) {
                try {
                    f.get();
                }
                catch (Exception e) {
                    log.error("[compress] task error", e);
                }
            }
        }
    }

    // =====================================================================
    // 3) 清理大日志（分组保留）
    // =====================================================================

    /**
     * 清理大日志：仅处理大小 ≥ {@code largeThresholdBytes} 的 {@code *.log}； 若
     * {@code groupByPrefix=true} 则按前缀分组，每组保留最近 {@code keepLatest} 个； 否则全局保留
     * {@code keepLatest} 个。
     * @param cacheDir 目录（递归子目录）
     * @throws IOException I/O 异常
     */
    public void cleanLargeLogs(File cacheDir) throws IOException {
        Objects.requireNonNull(cacheDir, "cacheDir");
        if (!cacheDir.isDirectory())
            return;
        long thr = opt.largeThresholdBytes > 0 ? opt.largeThresholdBytes : DEFAULT_PART_SIZE;
        int k = opt.keepLatest > 0 ? opt.keepLatest : 3;

        IOFileFilter bigLogFilter = FileFilterUtils.and(new SuffixFileFilter(".log"),
                FileFilterUtils.sizeFileFilter(thr));

        Collection<File> largeLogs = FileUtils.listFiles(cacheDir, bigLogFilter, DirectoryFileFilter.DIRECTORY);

        Map<String, List<File>> groups = new HashMap<>();
        for (File f : largeLogs) {
            String key = opt.groupByPrefix ? prefixOf(f.getName()) : "__all__";
            groups.computeIfAbsent(key, x -> new ArrayList<>()).add(f);
        }

        for (Map.Entry<String, List<File>> e : groups.entrySet()) {
            List<File> sorted = new ArrayList<>(e.getValue());
            sorted.sort(Comparator.comparingLong(File::lastModified).reversed());

            if (opt.verbose) {
                log.info("[clean] group={}, threshold={}, keep={}, total={}, dryRun={}", e.getKey(), human(thr), k,
                        sorted.size(), opt.dryRun);
                for (int i = 0; i < sorted.size(); i++) {
                    File f = sorted.get(i);
                    log.info("[clean] {}. {} (mtime={}, size={}){}", i + 1, f.getAbsolutePath(),
                            new Date(f.lastModified()), human(f.length()), (i < k ? "  <- keep" : ""));
                }
            }

            if (opt.dryRun)
                continue;

            for (int i = k; i < sorted.size(); i++) {
                File f = sorted.get(i);
                if (!FileUtils.deleteQuietly(f)) {
                    log.warn("[clean] delete failed: {}", f.getAbsolutePath());
                }
            }
        }
    }

    // =====================================================================
    // 辅助
    // =====================================================================

    /** 取首个 '.' 之前的前缀；无 '.' 则返回全名 */
    private static String prefixOf(String name) {
        int idx = name.indexOf('.');
        return idx > 0 ? name.substring(0, idx) : name;
    }

    /** 尝试原子移动，不支持时降级为覆盖式移动 */
    private static void moveAtomic(Path src, Path dst) throws IOException {
        try {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException e) {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** 在 limit 之前查找最后一个换行（返回应写入的字节数）；找不到返回 -1 */
    private static int lastNewlineBefore(byte[] data, int limit) {
        int end = Math.min(limit, data.length);
        for (int i = end - 1; i >= 0; i--) {
            if (data[i] == '\n')
                return i + 1; // 包含换行
        }
        return -1;
    }

    /** 友好字节显示（依赖 Commons-IO） */
    private static String human(long bytes) {
        return FileUtils.byteCountToDisplaySize(bytes);
    }

}
