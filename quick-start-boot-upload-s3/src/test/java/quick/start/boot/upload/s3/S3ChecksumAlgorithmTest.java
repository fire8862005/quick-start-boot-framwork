package quick.start.boot.upload.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class S3ChecksumAlgorithmTest {

    private static final byte[] CHECK_VECTOR = "123456789".getBytes(StandardCharsets.US_ASCII);

    @ParameterizedTest
    @CsvSource({ "SHA256,15e2b0d3c33891ebb0f1ef609ec419420c20e320ce94c65fbc8c3312448eb225",
            "SHA1,f7c3bc1d808e04732adf679965ccc34ca7ae3441", "CRC32,cbf43926", "CRC32C,e3069283" })
    void standardVectorsAndInputValidation(S3ChecksumAlgorithm algorithm, String expectedHex) throws Exception {
        String expected = algorithm.fromHex(expectedHex);
        assertThat(algorithm.calculate(new ByteArrayInputStream(CHECK_VECTOR))).isEqualTo(expected);
        assertThat(algorithm.fromHex(expectedHex.toUpperCase(java.util.Locale.ROOT))).isEqualTo(expected);
        assertThat(algorithm.valid(expected)).isTrue();
        assertThat(algorithm.valid(null)).isFalse();
        assertThat(algorithm.valid("not base64")).isFalse();
        assertThat(algorithm.valid(Base64.getEncoder().encodeToString(CHECK_VECTOR))).isFalse();
        assertThatThrownBy(() -> algorithm.fromHex(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> algorithm.fromHex(expectedHex.substring(1)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> algorithm.fromHex("zz")).isInstanceOf(IllegalArgumentException.class);
    }

}
