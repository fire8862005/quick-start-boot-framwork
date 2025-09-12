package quick.start.boot.core.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * <p>FunctionsTest .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/9/11    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/9/11 19:20
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
class FunctionsTest {

    /* ==================== Optional 层 ==================== */
    @Nested
    class OptLayer {

        @ParameterizedTest
        @CsvSource({
                "123,123",
                " 42 ,42",
                "'',",
                "'  ',",
                "foo,"
        })
        void toInt(String in, Integer expected) {
            var opt = Functions.Opt.TO_INT.apply(in);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(expected);
        }

        @ParameterizedTest
        @MethodSource("decimalCases")
        void toDecimal(String in, String expectedPlain) {
            var opt = Functions.Opt.TO_DECIMAL.apply(in);
            if (expectedPlain == null) assertThat(opt).isEmpty();
            else assertThat(opt.map(BigDecimal::toPlainString)).contains(expectedPlain);
        }
        static Stream<Arguments> decimalCases() {
            return Stream.of(
                    Arguments.of("123.45", "123.45"),
                    Arguments.of("  1,234.50  ", "1234.50"),
                    Arguments.of("¥1,234.50", "1234.50"),
                    Arguments.of("(123.45)", "-123.45"),
                    Arguments.of(null, null),
                    Arguments.of("", null),
                    Arguments.of("abc", null)
            );
        }

        @ParameterizedTest
        @CsvSource({
                "foo,foo",
                "'  foo  ',foo",
                "'',",
                "'   ',"
        })
        void safeTrim(String in, String expected) {
            var opt = Functions.Opt.SAFE_TRIM.apply(in);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(expected);
        }

        @ParameterizedTest
        @CsvSource({
                "2025-09-11,2025-09-11",
                "20250911,2025-09-11",
                "2025/9/1,2025-09-01",
                "2025.9.1,2025-09-01",
                "11-09-2025,2025-09-11",
                "'',",
                "n/a,"
        })
        void toLocalDate_normal(String in, String expectedIso) {
            var opt = Functions.Opt.TO_LOCAL_DATE.apply(in);
            if (expectedIso == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(LocalDate.parse(expectedIso));
        }

        @ParameterizedTest
        @CsvSource({
                "2025–09–11,2025-09-11",     // en-dash
                "２０２５／０９／１１,2025-09-11", // 全角
                "2025年9月11日,2025-09-11"     // 中文
        })
        void toLocalDate_unicodeAndCn(String in, String expectedIso) {
            assertThat(Functions.Opt.TO_LOCAL_DATE.apply(in)).contains(LocalDate.parse(expectedIso));
        }

        @ParameterizedTest
        @CsvSource({
                "true,true","TRUE,true","1,true","yes,true","y,true","t,true",
                "0,false","no,false","n,false","f,false",
                "maybe,"
        })
        void toBooleanLoose(String in, Boolean expected) {
            var opt = Functions.Opt.TO_BOOLEAN_LOOSE.apply(in);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(expected);
        }

        @ParameterizedTest
        @CsvSource({
                "true,true","false,false","TRUE,true","FALSE,false","1,","yes,"
        })
        void toBooleanStrict(String in, Boolean expected) {
            var opt = Functions.Opt.TO_BOOLEAN_STRICT.apply(in);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(expected);
        }

        @ParameterizedTest
        @CsvSource({
                "0,0 B",
                "999,999 B",
                "1000,1.0 KB",
                "1536,1.5 KB",
                "-2048,-2.0 KB"
        })
        void fileSizeDecimal(long n, String expected) {
            assertThat(Functions.Opt.FILE_SIZE_DECIMAL.apply(n)).contains(expected);
        }

        @ParameterizedTest
        @CsvSource({
                "0,0 B",
                "1023,1023 B",
                "1024,1.0 KiB",
                "1536,1.5 KiB",
                "-2048,-2.0 KiB"
        })
        void fileSizeBinary(long n, String expected) {
            assertThat(Functions.Opt.FILE_SIZE_BINARY.apply(n)).contains(expected);
        }

        @Nested
        class Naming {

            @ParameterizedTest
            @CsvSource({
                    "userId,user_id",
                    "URLValue,url_value",
                    "HTTPServer,http_server",
                    "userID,user_id",
                    "XMLHTTPReq,xmlhttp_req",
                    "SimpleXML,simple_xml",
                    "iPhoneX,i_phone_x",
                    "A,a",
                    "aB,a_b",
                    "JSON2XML,json2_xml",
                    "userXYZName,user_xyz_name"
            })
            void camelToUnderscore_cases(String in, String expected) {
                assertThat(Functions.Opt.CAMEL_TO_UNDERSCORE.apply(in)).contains(expected);
            }

            @ParameterizedTest
            @CsvSource({
                    "url_value,urlValue",
                    "http_server,httpServer",
                    "user_id,userId",
                    "xmlhttp_req,xmlhttpReq",
                    "simple_xml,simpleXml",
                    "i_phone_x,iPhoneX",
                    "a_b,aB",
                    "leading__underscores,leadingUnderscores",
                    "_trailing_,trailing",
                    "json2_xml,json2Xml",
                    "____,",
                    ","
            })
            void underscoreToCamel_cases(String in, String expected) {
                var opt = Functions.Opt.UNDERSCORE_TO_CAMEL.apply(in);
                if (expected == null) {
                    // 全是下划线或 null -> 返回空串（Optional.of("")）
                    assertThat(opt).contains("");
                } else {
                    assertThat(opt).contains(expected);
                }
            }

            @Test
            void roundTrip_camel_to_snake_back_to_lowerCamel() {
                List<String> inputs = List.of(
                        "userId","URLValue","HTTPServer","userID",
                        "XMLHTTPReq","SimpleXML","iPhoneX","aB","JSON2XML","userXYZName"
                );
                for (String camel : inputs) {
                    String snake = Functions.Opt.CAMEL_TO_UNDERSCORE.apply(camel).orElseThrow();
                    String lowerCamel = Functions.Opt.UNDERSCORE_TO_CAMEL.apply(snake).orElseThrow();
                    assertThat(lowerCamel).isNotBlank();
                    assertThat(Functions.Opt.CAMEL_TO_UNDERSCORE.apply(lowerCamel)).contains(snake);
                }
            }
        }

        @Test
        void wrapGeneric() {
            var w = Functions.Opt.WRAP();
            assertThat(w.apply("x")).contains("x");
            assertThat(w.apply(null)).isEmpty();
        }
    }

    /* ==================== null 兼容层 ==================== */
    @Nested
    class NullCompatLayer {

        @ParameterizedTest
        @CsvSource({"123,123","foo,"})
        void toInt(String in, Integer expected) {
            assertThat(Functions.TO_INT.apply(in)).isEqualTo(expected);
        }

        @ParameterizedTest
        @MethodSource("decimalCases")
        void toDecimal(String in, String expectedPlain) {
            var bd = Functions.TO_DECIMAL.apply(in);
            if (expectedPlain == null) assertThat(bd).isNull();
            else assertThat(bd.toPlainString()).isEqualTo(expectedPlain);
        }
        static Stream<Arguments> decimalCases() {
            return Stream.of(
                    Arguments.of("(12.3)", "-12.3"),
                    Arguments.of("1,234.00", "1234.00"),
                    Arguments.of("abc", null)
            );
        }

        @ParameterizedTest
        @CsvSource({
                "1.234,1.23",
                "1.235,1.24",
                "1.236,1.24",
                "'',",
                "'  ',"
        })
        void scale2(String in, String expected) {
            BigDecimal bd = in == null || in.isBlank() ? null : new BigDecimal(in);
            var opt = Functions.Opt.SCALE2.apply(bd);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(new BigDecimal(expected));
        }

        @ParameterizedTest
        @CsvSource({
                "'  abc  ',abc",
                "'abc',abc",
                "'',",
                "'  ',",
                "'  null  ',null"
        })
        void safeTrim(String in, String expected) {
            var opt = Functions.Opt.SAFE_TRIM.apply(in);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(expected);
        }

        @ParameterizedTest
        @CsvSource({
                "2025-09-12,2025-09-12",
                "2020-02-29,2020-02-29",
                "'',",
                "'  ',",
                "invalid,"
        })
        void toLocalDate(String in, String expected) {
            var opt = Functions.Opt.TO_LOCAL_DATE.apply(in);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(LocalDate.parse(expected));
        }

        @ParameterizedTest
        @CsvSource({
                "true,true",
                "TRUE,true",
                "1,true",
                "yes,true",
                "y,true",
                "t,true",
                "false,false",
                "FALSE,false",
                "0,false",
                "no,false",
                "n,false",
                "f,false",
                "'',",       // 非法值
                "foo,"       // 非法值
        })
        void toBooleanLoose(String input, Boolean expected) {
            var opt = Functions.Opt.TO_BOOLEAN_LOOSE.apply(input);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(expected);
        }

        @ParameterizedTest
        @CsvSource({
                "true,true",
                "TRUE,true",
                "false,false",
                "FALSE,false",
                "1,",        // 非法值
                "yes,",      // 非法值
                "0,",        // 非法值
                "no,",       // 非法值
                "foo,"       // 非法值
        })
        void toBooleanStrict(String input, Boolean expected) {
            var opt = Functions.Opt.TO_BOOLEAN_STRICT.apply(input);
            if (expected == null) assertThat(opt).isEmpty();
            else assertThat(opt).contains(expected);
        }

        @Test
        void fileSize() {
            assertThat(Functions.FILE_SIZE_DECIMAL.apply(1000L)).isEqualTo("1.0 KB");
            assertThat(Functions.FILE_SIZE_BINARY.apply(1024L)).isEqualTo("1.0 KiB");
        }

        @Test
        void namingConversions() {
            assertThat(Functions.CAMEL_TO_UNDERSCORE.apply("URLValue")).isEqualTo("url_value");
            assertThat(Functions.UNDERSCORE_TO_CAMEL.apply("hello_world")).isEqualTo("helloWorld");
            assertThat(Functions.UNDERSCORE_TO_UPPER_CAMEL.apply("hello_world")).isEqualTo("HelloWorld");
        }

        @Test
        void orNullHelper() {
            var val = Functions.orNull(Optional.of("x"));
            assertThat(val).isEqualTo("x");
            assertThat(Functions.orNull(Optional.<String>empty())).isNull();
        }
    }
}
