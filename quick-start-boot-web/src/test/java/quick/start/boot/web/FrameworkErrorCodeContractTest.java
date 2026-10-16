package quick.start.boot.web;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import quick.start.boot.core.enums.CommonErrorCode;
import quick.start.boot.core.exception.ErrorCode;
import quick.start.boot.json.api.exception.JsonErrorCode;

import static org.assertj.core.api.Assertions.assertThat;

class FrameworkErrorCodeContractTest {

    @Test
    void frameworkCodesAreUniqueAndStayWithinAllocatedRanges() {
        List<String> commonCodes = Arrays.stream(CommonErrorCode.values()).map(ErrorCode::getCode).toList();
        List<String> jsonCodes = Arrays.stream(JsonErrorCode.values()).map(ErrorCode::getCode).toList();

        assertThat(commonCodes).allMatch(code -> code.matches("[1-3][0-9]{3}"));
        assertThat(jsonCodes).allMatch(code -> code.matches("4[0-9]{3}"));
        assertThat(Stream.concat(commonCodes.stream(), jsonCodes.stream()).toList()).doesNotHaveDuplicates()
            .doesNotContain("0");
    }

}
