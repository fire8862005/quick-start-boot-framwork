package quick.start.boot.web;

import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.annotation.Validated;
import org.springframework.validation.beanvalidation.MethodValidationInterceptor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.context.request.ServletWebRequest;

import quick.start.boot.core.exception.ErrorCode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WebExceptionBoundaryTest {

    @Test
    void distinguishesAopParameterAndReturnValueViolations() throws Exception {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            ProxyFactory proxy = new ProxyFactory(new ValidatedService());
            proxy.addAdvice(new MethodValidationInterceptor(factory.getValidator()));
            MockMvc mvc = mvc(new ValidationController((ValidatedService) proxy.getProxy()));

            mvc.perform(get("/input"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"code\":\"5400\",\"msg\":\"请求参数不正确\",\"data\":null}", true));
            mvc.perform(get("/output"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("{\"code\":\"5500\",\"msg\":\"服务器内部错误\",\"data\":null}", true));
        }
    }

    @Test
    void preservesWrappedStatusAndHeadersWithoutExposingReason() throws Exception {
        ResponseStatusException cause = new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "secret-reason") {
            @Override
            public HttpHeaders getHeaders() {
                HttpHeaders headers = new HttpHeaders();
                headers.set(HttpHeaders.RETRY_AFTER, "30");
                return headers;
            }
        };
        mvc(new FailureController(new IllegalStateException("secret-wrapper", new RuntimeException(cause))))
            .perform(get("/failure"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string(HttpHeaders.RETRY_AFTER, "30"))
            .andExpect(content().json("{\"code\":\"5429\",\"msg\":\"请求过于频繁\",\"data\":null}", true));
    }

    @Test
    void preservesWrappedResponseStatusAnnotation() throws Exception {
        mvc(new FailureController(new RuntimeException(new ForbiddenException()))).perform(get("/failure"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("5403"));
    }

    @Test
    void outerDeclaredStatusTakesPrecedenceOverCause() throws Exception {
        ResponseStatusException outer = new ResponseStatusException(HttpStatus.CONFLICT, "secret-reason",
                new ForbiddenException());
        mvc(new FailureController(outer)).perform(get("/failure"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("5409"));
    }

    @Test
    void statusLookupTerminatesForCyclicCauseChain() {
        RuntimeException first = new RuntimeException("first");
        RuntimeException second = new RuntimeException("second", first);
        first.initCause(second);
        // Spring 的 MVC 分发在进入 Advice 前会递归读取 cause，此处只验证本处理器新增的遍历。
        var request = new ServletWebRequest(new MockHttpServletRequest(), new MockHttpServletResponse());
        var response = new GlobalWebExceptionHandler().handleUnexpectedException(first, request);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isEqualTo(ApiResponse.failure("5500", "服务器内部错误"));
    }

    @Test
    void mapsHttpStatusesToSafeMessages() {
        Map<HttpStatus, String> expectedMessages = Map.ofEntries(Map.entry(HttpStatus.BAD_REQUEST, "请求参数不正确"),
                Map.entry(HttpStatus.UNAUTHORIZED, "请先完成身份认证"), Map.entry(HttpStatus.FORBIDDEN, "无权访问该资源"),
                Map.entry(HttpStatus.NOT_FOUND, "请求的资源不存在"), Map.entry(HttpStatus.METHOD_NOT_ALLOWED, "不支持该请求方法"),
                Map.entry(HttpStatus.NOT_ACCEPTABLE, "不支持该响应媒体类型"), Map.entry(HttpStatus.CONFLICT, "请求与当前资源状态冲突"),
                Map.entry(HttpStatus.PAYLOAD_TOO_LARGE, "上传内容过大"),
                Map.entry(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "不支持该请求媒体类型"),
                Map.entry(HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁"), Map.entry(HttpStatus.SERVICE_UNAVAILABLE, "服务暂时不可用"),
                Map.entry(HttpStatus.I_AM_A_TEAPOT, "请求处理失败"), Map.entry(HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误"));

        expectedMessages.forEach((status, expectedMessage) -> {
            var request = new ServletWebRequest(new MockHttpServletRequest(), new MockHttpServletResponse());
            var response = new GlobalWebExceptionHandler()
                .handleUnexpectedException(new ResponseStatusException(status, "must not leak"), request);

            assertThat(response.getStatusCode()).isEqualTo(status);
            assertThat(response.getBody())
                .isEqualTo(ApiResponse.failure(Integer.toString(5000 + status.value()), expectedMessage));
        });
    }

    @Test
    void failureFactoriesRejectReservedSuccessCode() {
        ErrorCode success = new ErrorCode() {
            @Override
            public String getCode() {
                return "0";
            }

            @Override
            public String getMessage() {
                return "错误";
            }
        };
        assertThatThrownBy(() -> ApiResponse.failure("0", "错误")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ApiResponse.failure(success)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ApiResponse.success(null).code()).isEqualTo("0");
        assertThat(ApiResponse.failure("DOMAIN_ERROR", "错误").code()).isEqualTo("DOMAIN_ERROR");
    }

    private MockMvc mvc(Object controller) {
        return MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalWebExceptionHandler()).build();
    }

    @Validated
    public static class ValidatedService {

        public String input(@NotBlank String value) {
            return value;
        }

        @NotBlank
        public String output() {
            return "";
        }

    }

    @RestController
    static class ValidationController {

        private final ValidatedService service;

        ValidationController(ValidatedService service) {
            this.service = service;
        }

        @GetMapping("/input")
        String input() {
            return service.input("");
        }

        @GetMapping("/output")
        String output() {
            return service.output();
        }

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

    @ResponseStatus(HttpStatus.FORBIDDEN)
    static class ForbiddenException extends RuntimeException {

    }

}
