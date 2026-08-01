package quick.start.boot.core.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * # Functions
 * <p>
 * 一个纯工具类，收录了常用的「安全转换」「命名风格互转」「文件大小格式化」等函数式工具。 设计上同时提供两层 API：
 * <ul>
 * <li><b>Opt 层</b>：全部返回 {@code Optional<T>}，便于链式处理与显式空值表达，推荐在新代码中使用；</li>
 * <li><b>兼容层</b>：与 Opt 同名但直接返回可能为 {@code null} 的值，便于与既有代码对接。</li>
 * </ul>
 * 特点：
 * <ul>
 * <li>函数式：均为 {@link Function} ，易于与 Stream、map/flatMap 组合；</li>
 * <li>可空安全：Opt 层杜绝 NPE；</li>
 * <li>本地化友好：日期解析支持全角/中文/多分隔符；</li>
 * <li>对输入宽容：数字/金额清洗会移除无关字符、千分位逗号与会计负号（括号）。</li>
 * </ul>
 * <p>
 * <b>线程安全</b>：所有对象均为不可变常量与无状态静态方法，线程安全，可在多线程环境中复用。
 *
 * <h2>快速示例</h2> <pre>{@code
 * // 整数
 * Optional<Integer> i = Functions.Opt.TO_INT.apply(" 42 "); // Optional[42]
 * Integer i2 = Functions.TO_INT.apply("oops");              // null
 *
 * // 金额（会计负号/千分位/杂字符）
 * BigDecimal d = Functions.TO_DECIMAL.apply("($1,234.50) "); // -1234.50
 * BigDecimal s2 = Functions.SCALE2.apply(d);                  // -1234.50（保留2位，四舍五入）
 *
 * // 布尔
 * Boolean b1 = Functions.TO_BOOLEAN_LOOSE.apply("Yes");      // true
 * Boolean b2 = Functions.TO_BOOLEAN_STRICT.apply("1");       // null
 *
 * // 日期
 * LocalDate dt = Functions.TO_LOCAL_DATE.apply("２０２5年9月11日"); // 2025-09-11
 *
 * // 命名风格
 * String s = Functions.CAMEL_TO_UNDERSCORE.apply("URLParserV2"); // url_parser_v2
 * String c = Functions.UNDERSCORE_TO_UPPER_CAMEL.apply("user_id"); // UserId
 *
 * // 文件大小
 * String h1 = Functions.FILE_SIZE_DECIMAL.apply(1536L); // 1.5 KB
 * String h2 = Functions.FILE_SIZE_BINARY.apply(1536L);  // 1.5 KiB
 * }
 * </pre>
 */
public final class Functions {

    /** 工具类不允许实例化 */
    private Functions() {
    }

    /* ========================== Optional 风格（主推） ========================== */

    /**
     * 提供返回 {@code Optional<T>} 的安全函数族。
     * <p>
     * 建议新代码优先使用本层，避免 {@code null} 带来的歧义。
     * </p>
     */
    public static final class Opt {

        private Opt() {
        }

        // —— 预编译正则（命名转换）——
        /**
         * 处理类似 {@code URLParser} → 在大写缩写与后续单词之间插入下划线：{@code URL_Parser}
         * <p>
         * 分两步：
         * <ol>
         * <li>ACRONYM_BEFORE_WORD：在连续大写（缩写）与「大写+小写」边界处加下划线；</li>
         * <li>LOWER_UPPER_BOUNDARY：在小写/数字与大写的边界处加下划线。</li>
         * </ol>
         */
        private static final Pattern ACRONYM_BEFORE_WORD = Pattern.compile("([A-Z]+)([A-Z][a-z])");

        private static final Pattern LOWER_UPPER_BOUNDARY = Pattern.compile("([a-z\\d])([A-Z])");

        // —— 金额清洗 ——
        /**
         * 保留数字、加号、减号、小数点与括号（会计负号），其它全部去除。
         * <p>
         * 用于宽容地清洗形如 {@code "￥(1,234.56)元"} 的输入。
         * </p>
         */
        private static final Pattern NON_DIGITS = Pattern.compile("[^0-9.+\\-()]");

        /**
         * 移除千分位逗号：仅当逗号左右分别满足「若干数字」与「恰 3 位数字」时生效，避免误删坐标/代码中的逗号。
         */
        private static final Pattern THOUSANDS_COMMA = Pattern.compile("(?<=\\d),(?=\\d{3}(\\D|$))");

        /* ============== 数字/金额 ============== */

        /**
         * 宽容地将字符串解析为整数。
         * @apiNote 空白/非法返回 {@code Optional.empty()}
         * @since 1.0
         */
        public static final Function<String, Optional<Integer>> TO_INT = s -> {
            if (s == null || s.isBlank())
                return Optional.empty();
            try {
                return Optional.of(Integer.parseInt(s.trim()));
            }
            catch (NumberFormatException e) {
                return Optional.empty();
            }
        };

        /**
         * 宽容地将字符串解析为 {@link BigDecimal}。
         * <p>
         * 处理规则：
         * </p>
         * <ul>
         * <li>先移除非数字/加减号/小数点/括号之外的字符（货币符号、空格、中文等）；</li>
         * <li>安全去除千分位逗号；</li>
         * <li>支持「会计负号」格式：{@code (123.45)} → {@code -123.45}；</li>
         * <li>解析失败返回 {@code Optional.empty()}。</li>
         * </ul>
         * @sample {@code "(￥1,234.50)元" → -1234.50}
         */
        public static final Function<String, Optional<BigDecimal>> TO_DECIMAL = s -> {
            if (s == null || s.isBlank())
                return Optional.empty();
            String x = s.trim();
            x = NON_DIGITS.matcher(x).replaceAll("");
            x = THOUSANDS_COMMA.matcher(x).replaceAll("");
            boolean negParen = x.startsWith("(") && x.endsWith(")");
            if (negParen)
                x = x.substring(1, x.length() - 1);
            try {
                BigDecimal v = new BigDecimal(x);
                return Optional.of(negParen ? v.negate() : v);
            }
            catch (Exception e) {
                return Optional.empty();
            }
        };

        /**
         * 将 {@link BigDecimal} 四舍五入到 2 位小数；输入为 {@code null} 则返回 empty。
         * @see RoundingMode#HALF_UP
         */
        public static final Function<BigDecimal, Optional<BigDecimal>> SCALE2 = b -> Optional.ofNullable(b)
            .map(v -> v.setScale(2, RoundingMode.HALF_UP));

        /**
         * 安全去首尾空格；{@code null} → empty，空串也会被过滤掉（empty）。
         */
        public static final Function<String, Optional<String>> SAFE_TRIM = s -> Optional.ofNullable(s)
            .map(String::trim)
            .filter(t -> !t.isEmpty());

        /* ============== 日期（归一化全角/破折号/中文） ============== */

        /**
         * 归一化日期中的全角字符与分隔符，支持中文「年/月/日」。
         * <p>
         * 示例：{@code ２０２５年9月11日} → {@code 2025-9-11}
         * </p>
         */
        private static String normalizeDateAscii(String s) {
            if (s == null)
                return null;
            String x = s.trim();
            if (x.isEmpty())
                return x;
            // 连字符/斜杠/点 → ASCII
            x = x.replace('\u2012', '-')
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .replace('\u2212', '-')
                .replace('／', '/')
                .replace('．', '.')
                .replace('。', '.');
            // 中文日期 → "yyyy-M-d"
            x = x.replace("年", "-").replace("月", "-").replace("日", "");
            // 全角数字 → 半角
            StringBuilder sb = new StringBuilder(x.length());
            for (int i = 0; i < x.length(); i++) {
                char c = x.charAt(i);
                sb.append((c >= '０' && c <= '９') ? (char) (c - '０' + '0') : c);
            }
            return sb.toString();
        }

        /**
         * 宽容地解析常见日期格式为 {@link LocalDate}。
         * <p>
         * 支持的格式（在 {@code normalizeDateAscii} 归一化之后）：
         * </p>
         * <ul>
         * <li>{@link DateTimeFormatter#ISO_DATE}：{@code 2025-09-11}</li>
         * <li>{@link DateTimeFormatter#BASIC_ISO_DATE}：{@code 20250911}</li>
         * <li>{@code yyyy-M-d / yyyy.M.d / yyyy/M/d}</li>
         * <li>{@code d-M-yyyy / d.M.yyyy / d/M/yyyy}</li>
         * </ul>
         * <p>
         * 任一格式匹配即返回，否则 empty。
         * </p>
         */
        public static final Function<String, Optional<LocalDate>> TO_LOCAL_DATE = s -> {
            String x = normalizeDateAscii(s);
            if (x == null || x.isEmpty())
                return Optional.empty();
            DateTimeFormatter[] F = new DateTimeFormatter[] { DateTimeFormatter.ISO_DATE, // 2025-09-11
                    DateTimeFormatter.BASIC_ISO_DATE, // 20250911
                    DateTimeFormatter.ofPattern("yyyy-M-d"), DateTimeFormatter.ofPattern("yyyy.M.d"),
                    DateTimeFormatter.ofPattern("yyyy/M/d"), DateTimeFormatter.ofPattern("d-M-yyyy"),
                    DateTimeFormatter.ofPattern("d.M.yyyy"), DateTimeFormatter.ofPattern("d/M/yyyy") };
            for (DateTimeFormatter f : F) {
                try {
                    return Optional.of(LocalDate.parse(x, f));
                }
                catch (Exception ignore) {
                }
            }
            return Optional.empty();
        };

        /* ============== 布尔 ============== */

        /**
         * 宽松布尔解析：支持 {@code 1/0, true/false, yes/no, y/n, t/f}（大小写不敏感）。
         * <p>
         * 其它输入返回 empty。
         * </p>
         */
        public static final Function<String, Optional<Boolean>> TO_BOOLEAN_LOOSE = s -> {
            if (s == null)
                return Optional.empty();
            String v = s.trim().toLowerCase(Locale.ROOT);
            if (Arrays.asList("1", "true", "yes", "y", "t").contains(v))
                return Optional.of(Boolean.TRUE);
            if (Arrays.asList("0", "false", "no", "n", "f").contains(v))
                return Optional.of(Boolean.FALSE);
            return Optional.empty();
        };

        /**
         * 严格布尔解析：仅接受 {@code true/false}（大小写不敏感）。
         */
        public static final Function<String, Optional<Boolean>> TO_BOOLEAN_STRICT = s -> {
            if (s == null)
                return Optional.empty();
            String v = s.trim();
            if ("true".equalsIgnoreCase(v))
                return Optional.of(Boolean.TRUE);
            if ("false".equalsIgnoreCase(v))
                return Optional.of(Boolean.FALSE);
            return Optional.empty();
        };

        /* ============== 文件大小格式化 ============== */

        /**
         * 十进制（国际单位）文件大小格式化：KB/MB/GB/...
         * <p>
         * 1000 进位，保留 1 位小数；负数保留符号。
         * </p>
         * @return 例如 {@code 1536 → "1.5 KB"}
         */
        public static final Function<Long, Optional<String>> FILE_SIZE_DECIMAL = size -> {
            if (size == null)
                return Optional.empty();
            long n = Math.abs(size);
            String sign = size < 0 ? "-" : "";
            if (n < 1000)
                return Optional.of(sign + n + " B");
            final String[] units = { "KB", "MB", "GB", "TB", "PB", "EB" };
            int i = 0;
            double val = n;
            while (val >= 1000 && i < units.length) {
                val /= 1000;
                i++;
            }
            return Optional.of(sign + new DecimalFormat("#,##0.0").format(val) + " " + units[i - 1]);
        };

        /**
         * 二进制（IEC）文件大小格式化：KiB/MiB/GiB/...
         * <p>
         * 1024 进位，保留 1 位小数；负数保留符号。
         * </p>
         * @return 例如 {@code 1536 → "1.5 KiB"}
         */
        public static final Function<Long, Optional<String>> FILE_SIZE_BINARY = size -> {
            if (size == null)
                return Optional.empty();
            long n = Math.abs(size);
            String sign = size < 0 ? "-" : "";
            if (n < 1024)
                return Optional.of(sign + n + " B");
            final String[] units = { "KiB", "MiB", "GiB", "TiB", "PiB", "EiB" };
            int i = 0;
            double val = n;
            while (val >= 1024 && i < units.length) {
                val /= 1024;
                i++;
            }
            return Optional.of(sign + new DecimalFormat("#,##0.0").format(val) + " " + units[i - 1]);
        };

        /* ============== 命名风格 ============== */

        /**
         * 驼峰 → 下划线（含缩写场景）：
         * <ul>
         * <li>{@code userId} → {@code user_id}</li>
         * <li>{@code URLParserV2} → {@code url_parser_v2}</li>
         * </ul>
         * <p>
         * 实现细节：先处理缩写-单词边界，再处理小写/数字-大写边界。
         * </p>
         */
        public static final Function<String, Optional<String>> CAMEL_TO_UNDERSCORE = s -> Optional.ofNullable(s)
            .map(str -> {
                String step1 = ACRONYM_BEFORE_WORD.matcher(str).replaceAll("$1_$2");
                String step2 = LOWER_UPPER_BOUNDARY.matcher(step1).replaceAll("$1_$2");
                return step2.toLowerCase(Locale.ROOT);
            });

        /**
         * 下划线 → 小驼峰。
         * <p>
         * 允许多个下划线作分隔，忽略空段；{@code null} 将返回 {@code Optional.of("")}
         * </p>
         * <ul>
         * <li>{@code user_id} → {@code userId}</li>
         * <li>{@code __to__url__} → {@code toUrl}</li>
         * </ul>
         */
        public static final Function<String, Optional<String>> UNDERSCORE_TO_CAMEL = s -> {
            if (s == null)
                return Optional.of("");
            String[] segs = s.split("_+");
            StringBuilder sb = new StringBuilder();
            boolean firstSet = false;
            for (String raw : segs) {
                if (raw == null || raw.isEmpty())
                    continue;
                String seg = raw.toLowerCase(Locale.ROOT);
                if (!firstSet) {
                    sb.append(seg);
                    firstSet = true;
                }
                else {
                    sb.append(Character.toUpperCase(seg.charAt(0))).append(seg.substring(1));
                }
            }
            return Optional.of(sb.toString());
        };

        /**
         * 下划线 → 大驼峰（首字母再大写）。
         * <p>
         * 若转换后为空串，则直接返回空串。
         * </p>
         */
        public static final Function<String, Optional<String>> UNDERSCORE_TO_UPPER_CAMEL = s -> UNDERSCORE_TO_CAMEL
            .apply(s)
            .map(v -> v.isEmpty() ? v : Character.toUpperCase(v.charAt(0)) + v.substring(1));

        /**
         * 泛型 Optional 包装器：将值包装为 {@code Optional.ofNullable(value)}。
         * <p>
         * 可用于统一 Optional 风格。
         * </p>
         */
        public static <T> Function<T, Optional<T>> WRAP() {
            return Optional::ofNullable;
        }

    }

    /* ========================== null 兼容层（同名便捷 API） ========================== */
    // 说明：以下函数直接返回值或 null，便于老代码对接；其内部均委托给 Opt 层实现。

    /** @see Opt#TO_INT */
    public static final Function<String, Integer> TO_INT = s -> Opt.TO_INT.apply(s).orElse(null);

    /** @see Opt#TO_DECIMAL */
    public static final Function<String, BigDecimal> TO_DECIMAL = s -> Opt.TO_DECIMAL.apply(s).orElse(null);

    /** @see Opt#SCALE2 */
    public static final Function<BigDecimal, BigDecimal> SCALE2 = b -> Opt.SCALE2.apply(b).orElse(null);

    /** @see Opt#SAFE_TRIM */
    public static final Function<String, String> SAFE_TRIM = s -> Opt.SAFE_TRIM.apply(s).orElse(null);

    /** @see Opt#TO_LOCAL_DATE */
    public static final Function<String, LocalDate> TO_LOCAL_DATE = s -> Opt.TO_LOCAL_DATE.apply(s).orElse(null);

    /** @see Opt#TO_BOOLEAN_LOOSE */
    public static final Function<String, Boolean> TO_BOOLEAN_LOOSE = s -> Opt.TO_BOOLEAN_LOOSE.apply(s).orElse(null);

    /** @see Opt#TO_BOOLEAN_STRICT */
    public static final Function<String, Boolean> TO_BOOLEAN_STRICT = s -> Opt.TO_BOOLEAN_STRICT.apply(s).orElse(null);

    /** @see Opt#FILE_SIZE_DECIMAL */
    public static final Function<Long, String> FILE_SIZE_DECIMAL = n -> Opt.FILE_SIZE_DECIMAL.apply(n).orElse(null);

    /** @see Opt#FILE_SIZE_BINARY */
    public static final Function<Long, String> FILE_SIZE_BINARY = n -> Opt.FILE_SIZE_BINARY.apply(n).orElse(null);

    /** @see Opt#CAMEL_TO_UNDERSCORE */
    public static final Function<String, String> CAMEL_TO_UNDERSCORE = s -> Opt.CAMEL_TO_UNDERSCORE.apply(s)
        .orElse(null);

    /** @see Opt#UNDERSCORE_TO_CAMEL */
    public static final Function<String, String> UNDERSCORE_TO_CAMEL = s -> Opt.UNDERSCORE_TO_CAMEL.apply(s)
        .orElse(null);

    /** @see Opt#UNDERSCORE_TO_UPPER_CAMEL */
    public static final Function<String, String> UNDERSCORE_TO_UPPER_CAMEL = s -> Opt.UNDERSCORE_TO_UPPER_CAMEL.apply(s)
        .orElse(null);

    /**
     * 从 {@code Optional<T>} 取值（或 {@code null}）。
     * <p>
     * 语法糖：{@code Functions.orNull(optional)}
     * </p>
     */
    public static <T> T orNull(Optional<T> opt) {
        return opt.orElse(null);
    }

}
