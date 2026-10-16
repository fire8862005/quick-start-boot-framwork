package quick.start.boot.web;

import java.time.Duration;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.dw.idempotent.DuplicateExecutionException;
import org.dw.idempotent.IdempotentLeaseLostException;
import org.dw.ratelimit.RateLimitExceededException;
import org.dw.ratelimit.RateLimitResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import quick.start.boot.core.enums.CommonErrorCode;
import quick.start.boot.core.exception.LoginExpiredException;
import quick.start.boot.core.exception.NotAuthenticatedException;
import quick.start.boot.core.exception.PermissionDeniedException;
import quick.start.boot.json.api.exception.JsonSerializeException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ComponentBusinessExceptionHttpTest {

    @ParameterizedTest
    @MethodSource("businessFailures")
    void businessFailuresUseHttp200WithoutLeakingDiagnostics(RuntimeException failure, String code, String message)
            throws Exception {
        mvc(failure).perform(get("/failure"))
            .andExpect(status().isOk())
            .andExpect(content().json("{\"code\":\"" + code + "\",\"msg\":\"" + message + "\",\"data\":null}", true));
    }

    static Stream<Arguments> businessFailures() {
        Throwable cause = new IllegalStateException("secret-token-and-permission-details");
        return Stream.of(Arguments.of(new NotAuthenticatedException(cause), "2001", "请先登录"),
                Arguments.of(new LoginExpiredException(cause), "2002", "登录已失效，请重新登录"),
                Arguments.of(new PermissionDeniedException(cause), "2003", "无权执行该操作"),
                Arguments.of(new RateLimitExceededException("internal-resource",
                        new RateLimitResult(false, 0, Duration.ofSeconds(10))), "3001", "请求过于频繁，请稍后重试"),
                Arguments.of(new DuplicateExecutionException("internal-resource"), "3002", "请求重复，请勿重复提交"));
    }

    @ParameterizedTest
    @MethodSource("technicalFailures")
    void technicalFailuresPreserveSafeNumericCodes(RuntimeException failure, String code) throws Exception {
        mvc(failure).perform(get("/failure"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().json("{\"code\":\"" + code + "\",\"msg\":\"服务器内部错误\",\"data\":null}", true));
    }

    static Stream<Arguments> technicalFailures() {
        return Stream.of(Arguments.of(new IdempotentLeaseLostException("internal-resource"), "5500"),
                Arguments.of(new DataAccessResourceFailureException("secret-redis-connection"), "5500"),
                Arguments.of(
                        new JsonSerializeException("secret-json-content", new IllegalStateException("secret-cause")),
                        "4002"));
    }

    @Test
    void authenticationFilterCanWriteSameEnvelopeBeforeMvc() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new FailureController(new IllegalStateException("must not execute")))
            .setControllerAdvice(new GlobalWebExceptionHandler())
            .addFilter((request, response, chain) -> {
                HttpServletResponse http = (HttpServletResponse) response;
                http.setStatus(HttpServletResponse.SC_OK);
                http.setContentType(MediaType.APPLICATION_JSON_VALUE);
                mapper.writeValue(http.getOutputStream(), ApiResponse.failure(CommonErrorCode.LOGIN_EXPIRED));
            })
            .build();
        mvc.perform(get("/failure"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("{\"code\":\"2002\",\"msg\":\"登录已失效，请重新登录\",\"data\":null}", true));
    }

    private MockMvc mvc(RuntimeException failure) {
        return MockMvcBuilders.standaloneSetup(new FailureController(failure))
            .setControllerAdvice(new GlobalWebExceptionHandler())
            .build();
    }

    @RestController
    static class FailureController {

        private final RuntimeException failure;

        FailureController(RuntimeException failure) {
            this.failure = failure;
        }

        @GetMapping("/failure")
        void fail() {
            throw failure;
        }

    }

}
