package quick.start.boot.core.utils;

/**
 * <p>Functions .
 *
 * <p>change history:
 // ✅ 新代码（推荐 Optional）
 int port = Functions.Opt.TO_INT.apply("8080").orElse(80);
 BigDecimal price = Functions.Opt.TO_DECIMAL.apply("¥1,234.50").map(Functions.SCALE2).orElse(BigDecimal.ZERO);

 // ✅ 老代码（保留 null 语义）
 Integer n = Functions.TO_INT.apply("foo");          // => null
 Map<String,Object> m = Functions.JSON_TO_MAP.apply(null); // => emptyMap()
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/9/11    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/9/11 15:13
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */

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

public final class Functions {

    private Functions() {}

    /* ========================== Optional 风格（主推） ========================== */
    public static final class Opt {
        private Opt() {}

        // —— 预编译正则（命名转换）——
        private static final Pattern ACRONYM_BEFORE_WORD   = Pattern.compile("([A-Z]+)([A-Z][a-z])");
        private static final Pattern LOWER_UPPER_BOUNDARY  = Pattern.compile("([a-z\\d])([A-Z])");
        // —— 金额清洗 ——
        private static final Pattern NON_DIGITS            = Pattern.compile("[^0-9.+\\-()]");
        private static final Pattern THOUSANDS_COMMA       = Pattern.compile("(?<=\\d),(?=\\d{3}(\\D|$))");

        /* ============== 数字/金额 ============== */
        public static final Function<String, Optional<Integer>> TO_INT = s -> {
            if (s == null || s.isBlank()) return Optional.empty();
            try { return Optional.of(Integer.parseInt(s.trim())); }
            catch (NumberFormatException e) { return Optional.empty(); }
        };

        public static final Function<String, Optional<BigDecimal>> TO_DECIMAL = s -> {
            if (s == null || s.isBlank()) return Optional.empty();
            String x = s.trim();
            x = NON_DIGITS.matcher(x).replaceAll("");
            x = THOUSANDS_COMMA.matcher(x).replaceAll("");
            boolean negParen = x.startsWith("(") && x.endsWith(")");
            if (negParen) x = x.substring(1, x.length() - 1);
            try {
                BigDecimal v = new BigDecimal(x);
                return Optional.of(negParen ? v.negate() : v);
            } catch (Exception e) {
                return Optional.empty();
            }
        };

        public static final Function<BigDecimal, Optional<BigDecimal>> SCALE2 =
                b -> Optional.ofNullable(b).map(v -> v.setScale(2, RoundingMode.HALF_UP));

        public static final Function<String, Optional<String>> SAFE_TRIM =
                s -> Optional.ofNullable(s).map(String::trim).filter(t -> !t.isEmpty());

        /* ============== 日期（归一化全角/破折号/中文） ============== */
        private static String normalizeDateAscii(String s) {
            if (s == null) return null;
            String x = s.trim();
            if (x.isEmpty()) return x;
            // 连字符/斜杠/点 → ASCII
            x = x.replace('\u2012','-').replace('\u2013','-').replace('\u2014','-').replace('\u2212','-')
                    .replace('／','/').replace('．','.').replace('。','.');
            // 中文日期 → "yyyy-M-d"
            x = x.replace("年","-").replace("月","-").replace("日","");
            // 全角数字 → 半角
            StringBuilder sb = new StringBuilder(x.length());
            for (int i = 0; i < x.length(); i++) {
                char c = x.charAt(i);
                sb.append((c >= '０' && c <= '９') ? (char)(c - '０' + '0') : c);
            }
            return sb.toString();
        }

        public static final Function<String, Optional<LocalDate>> TO_LOCAL_DATE = s -> {
            String x = normalizeDateAscii(s);
            if (x == null || x.isEmpty()) return Optional.empty();
            DateTimeFormatter[] F = new DateTimeFormatter[] {
                    DateTimeFormatter.ISO_DATE,                       // 2025-09-11
                    DateTimeFormatter.BASIC_ISO_DATE,                 // 20250911
                    DateTimeFormatter.ofPattern("yyyy-M-d"),
                    DateTimeFormatter.ofPattern("yyyy.M.d"),
                    DateTimeFormatter.ofPattern("yyyy/M/d"),
                    DateTimeFormatter.ofPattern("d-M-yyyy"),
                    DateTimeFormatter.ofPattern("d.M.yyyy"),
                    DateTimeFormatter.ofPattern("d/M/yyyy")
            };
            for (DateTimeFormatter f : F) {
                try { return Optional.of(LocalDate.parse(x, f)); }
                catch (Exception ignore) {}
            }
            return Optional.empty();
        };

        /* ============== 布尔 ============== */
        public static final Function<String, Optional<Boolean>> TO_BOOLEAN_LOOSE = s -> {
            if (s == null) return Optional.empty();
            String v = s.trim().toLowerCase(Locale.ROOT);
            if (Arrays.asList("1","true","yes","y","t").contains(v))  return Optional.of(Boolean.TRUE);
            if (Arrays.asList("0","false","no","n","f").contains(v))  return Optional.of(Boolean.FALSE);
            return Optional.empty();
        };
        public static final Function<String, Optional<Boolean>> TO_BOOLEAN_STRICT = s -> {
            if (s == null) return Optional.empty();
            String v = s.trim();
            if ("true".equalsIgnoreCase(v))  return Optional.of(Boolean.TRUE);
            if ("false".equalsIgnoreCase(v)) return Optional.of(Boolean.FALSE);
            return Optional.empty();
        };

        /* ============== 文件大小格式化 ============== */
        public static final Function<Long, Optional<String>> FILE_SIZE_DECIMAL = size -> {
            if (size == null) return Optional.empty();
            long n = Math.abs(size);
            String sign = size < 0 ? "-" : "";
            if (n < 1000) return Optional.of(sign + n + " B");
            final String[] units = {"KB","MB","GB","TB","PB","EB"};
            int i = 0; double val = n;
            while (val >= 1000 && i < units.length) { val /= 1000; i++; }
            return Optional.of(sign + new DecimalFormat("#,##0.0").format(val) + " " + units[i - 1]);
        };
        public static final Function<Long, Optional<String>> FILE_SIZE_BINARY = size -> {
            if (size == null) return Optional.empty();
            long n = Math.abs(size);
            String sign = size < 0 ? "-" : "";
            if (n < 1024) return Optional.of(sign + n + " B");
            final String[] units = {"KiB","MiB","GiB","TiB","PiB","EiB"};
            int i = 0; double val = n;
            while (val >= 1024 && i < units.length) { val /= 1024; i++; }
            return Optional.of(sign + new DecimalFormat("#,##0.0").format(val) + " " + units[i - 1]);
        };

        /* ============== 命名风格 ============== */
        public static final Function<String, Optional<String>> CAMEL_TO_UNDERSCORE = s ->
                Optional.ofNullable(s).map(str -> {
                    String step1 = ACRONYM_BEFORE_WORD.matcher(str).replaceAll("$1_$2");
                    String step2 = LOWER_UPPER_BOUNDARY.matcher(step1).replaceAll("$1_$2");
                    return step2.toLowerCase(Locale.ROOT);
                });

        // null & 全下划线 => Optional.of("")
        public static final Function<String, Optional<String>> UNDERSCORE_TO_CAMEL = s -> {
            if (s == null) return Optional.of("");
            String[] segs = s.split("_+");
            StringBuilder sb = new StringBuilder();
            boolean firstSet = false;
            for (String raw : segs) {
                if (raw == null || raw.isEmpty()) continue;
                String seg = raw.toLowerCase(Locale.ROOT);
                if (!firstSet) { sb.append(seg); firstSet = true; }
                else { sb.append(Character.toUpperCase(seg.charAt(0))).append(seg.substring(1)); }
            }
            return Optional.of(sb.toString());
        };

        public static final Function<String, Optional<String>> UNDERSCORE_TO_UPPER_CAMEL =
                s -> UNDERSCORE_TO_CAMEL.apply(s).map(v -> v.isEmpty() ? v :
                        Character.toUpperCase(v.charAt(0)) + v.substring(1));

        // 泛型 Optional 包装器
        public static <T> Function<T, Optional<T>> WRAP() { return Optional::ofNullable; }
    }

    /* ========================== null 兼容层（同名便捷 API） ========================== */
    public static final Function<String, Integer> TO_INT =
            s -> Opt.TO_INT.apply(s).orElse(null);

    public static final Function<String, BigDecimal> TO_DECIMAL =
            s -> Opt.TO_DECIMAL.apply(s).orElse(null);

    public static final Function<BigDecimal, BigDecimal> SCALE2 =
            b -> Opt.SCALE2.apply(b).orElse(null);

    public static final Function<String, String> SAFE_TRIM =
            s -> Opt.SAFE_TRIM.apply(s).orElse(null);

    public static final Function<String, LocalDate> TO_LOCAL_DATE =
            s -> Opt.TO_LOCAL_DATE.apply(s).orElse(null);

    public static final Function<String, Boolean> TO_BOOLEAN_LOOSE =
            s -> Opt.TO_BOOLEAN_LOOSE.apply(s).orElse(null);

    public static final Function<String, Boolean> TO_BOOLEAN_STRICT =
            s -> Opt.TO_BOOLEAN_STRICT.apply(s).orElse(null);

    public static final Function<Long, String> FILE_SIZE_DECIMAL =
            n -> Opt.FILE_SIZE_DECIMAL.apply(n).orElse(null);

    public static final Function<Long, String> FILE_SIZE_BINARY =
            n -> Opt.FILE_SIZE_BINARY.apply(n).orElse(null);

    public static final Function<String, String> CAMEL_TO_UNDERSCORE =
            s -> Opt.CAMEL_TO_UNDERSCORE.apply(s).orElse(null);

    public static final Function<String, String> UNDERSCORE_TO_CAMEL =
            s -> Opt.UNDERSCORE_TO_CAMEL.apply(s).orElse(null);

    public static final Function<String, String> UNDERSCORE_TO_UPPER_CAMEL =
            s -> Opt.UNDERSCORE_TO_UPPER_CAMEL.apply(s).orElse(null);

    public static <T> T orNull(Optional<T> opt) { return opt.orElse(null); }
}

