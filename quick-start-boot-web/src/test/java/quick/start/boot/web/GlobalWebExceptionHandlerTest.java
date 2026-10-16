package quick.start.boot.web;

import java.util.Map;
import java.util.Set;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.annotation.Order;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;

import quick.start.boot.core.enums.CommonErrorCode;
import quick.start.boot.core.exception.BaseException;
import quick.start.boot.core.exception.BusinessException;
import quick.start.boot.core.exception.ErrorCode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalWebExceptionHandlerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalWebExceptionHandler())
            .build();
    }

    @Test
    void mapsDomainAndCommonBusinessErrorsToHttp200() throws Exception {
        mvc.perform(get("/business"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("10001"))
            .andExpect(jsonPath("$.msg").value("订单已关闭"))
            .andExpect(jsonPath("$.error").doesNotExist());
        mvc.perform(get("/business-override"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("1001"))
            .andExpect(jsonPath("$.msg").value("自定义业务提示"));
    }

    @Test
    void preservesMvcStatusesAndHeaders() throws Exception {
        mvc.perform(post("/business"))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(result -> assertThat(result.getResolvedException())
                .isInstanceOf(HttpRequestMethodNotSupportedException.class))
            .andExpect(header().string("Allow", "GET"))
            .andExpect(jsonPath("$.code").value("5405"));
        mvc.perform(post("/body").contentType(MediaType.TEXT_PLAIN).content("test"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.code").value("5415"));
        mvc.perform(get("/missing"))
            .andExpect(status().isNotFound())
            .andExpect(result -> assertThat(result.getResolvedException()).isInstanceOf(NoHandlerFoundException.class))
            .andExpect(jsonPath("$.code").value("5404"));
    }

    @Test
    void handlesInvalidRequestsWithoutExposingInput() throws Exception {
        mvc.perform(get("/number")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("5400"));
        mvc.perform(get("/number").param("value", "secret-input"))
            .andExpect(status().isBadRequest())
            .andExpect(result -> assertThat(result.getResolvedException())
                .isInstanceOf(MethodArgumentTypeMismatchException.class))
            .andExpect(jsonPath("$.msg").value("请求参数不正确"));
        mvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{broken"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("5400"));
        mvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(result -> assertThat(result.getResolvedException())
                .isInstanceOf(MethodArgumentNotValidException.class))
            .andExpect(jsonPath("$.code").value("5400"));
    }

    @Test
    void plainBindingFailureIsBadRequestWithoutExposingRejectedValues() throws Exception {
        mvc.perform(get("/binding"))
            .andExpect(status().isBadRequest())
            .andExpect(result -> assertThat(result.getResolvedException()).isExactlyInstanceOf(BindException.class))
            .andExpect(content().json("{\"code\":\"5400\",\"msg\":\"请求参数不正确\",\"data\":null}", true));
    }

    @Test
    void preservesExplicitStatusesAndHidesInternalMessages() throws Exception {
        mvc.perform(get("/status"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value("5429"))
            .andExpect(jsonPath("$.msg").value("请求过于频繁"));
        mvc.perform(get("/annotated")).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("5403"));
        mvc.perform(get("/unexpected"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().json("{\"code\":\"5500\",\"msg\":\"服务器内部错误\",\"data\":null}", true));
    }

    @Test
    void successResponseUsesSameEnvelope() throws Exception {
        mvc.perform(get("/success"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("0"))
            .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    void technicalBaseExceptionIsNotExposedAsBusinessFailure() throws Exception {
        mvc.perform(get("/technical"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().json("{\"code\":\"1003\",\"msg\":\"服务器内部错误\",\"data\":null}", true));
    }

    @Test
    void handlesMethodValidationAccordingToInputOrOutputDirection() throws Exception {
        mvc.perform(get("/constraint")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("5400"));
        mvc.perform(get("/validated").param("value", ""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("5400"));
        mvc.perform(get("/invalid-return"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("5500"));
    }

    @Test
    void applicationAdviceOverridesBusinessMapping() throws Exception {
        MockMvc customMvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalWebExceptionHandler(), new ApplicationAdvice())
            .build();
        customMvc.perform(get("/business"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("10001"))
            .andExpect(jsonPath("$.msg").value("应用业务提示"));
        customMvc.perform(get("/number"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("5400"));
    }

    @RestController
    static class TestController {

        @GetMapping("/business")
        void business() {
            throw new BusinessException(OrderErrorCode.ORDER_CLOSED);
        }

        @GetMapping("/business-override")
        void businessOverride() {
            throw new BusinessException(CommonErrorCode.BUSINESS_ERROR, "自定义业务提示");
        }

        @GetMapping("/number")
        int number(@RequestParam("value") int value) {
            return value;
        }

        @PostMapping("/body")
        Input body(@Valid @RequestBody Input input) {
            return input;
        }

        @GetMapping("/status")
        void explicitStatus() {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "secret-internal-reason");
        }

        @GetMapping("/annotated")
        void annotated() {
            throw new ForbiddenException();
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("secret-password", new RuntimeException("secret-cause"));
        }

        @GetMapping("/technical")
        void technical() {
            throw new TechnicalException();
        }

        @GetMapping("/success")
        ApiResponse<Map<String, Integer>> success() {
            return ApiResponse.success(Map.of("id", 1));
        }

        @GetMapping("/constraint")
        void constraint() {
            throw new ConstraintViolationException("secret-rejected-value", Set.of());
        }

        @GetMapping("/binding")
        void binding() throws BindException {
            BeanPropertyBindingResult errors = new BeanPropertyBindingResult(new Input("secret-input"), "input");
            errors.addError(
                    new FieldError("input", "name", "secret-input", false, null, null, "secret-validation-message"));
            throw new BindException(errors);
        }

        @GetMapping("/validated")
        String validated(@RequestParam("value") @NotBlank String value) {
            return value;
        }

        @GetMapping("/invalid-return")
        @NotBlank
        String invalidReturn() {
            return "";
        }

    }

    record Input(@NotBlank String name) {
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    static class ForbiddenException extends RuntimeException {

    }

    static class TechnicalException extends BaseException {

        TechnicalException() {
            super(CommonErrorCode.INTERNAL_ERROR, "secret-internal-details");
        }

    }

    enum OrderErrorCode implements ErrorCode {

        ORDER_CLOSED;

        @Override
        public String getCode() {
            return "10001";
        }

        @Override
        public String getMessage() {
            return "订单已关闭";
        }

    }

    @RestControllerAdvice
    @Order(0)
    static class ApplicationAdvice {

        @ExceptionHandler(BusinessException.class)
        ResponseEntity<ApiResponse<Void>> handle(BusinessException exception) {
            return ResponseEntity.ok(ApiResponse.failure(exception.getErrorCode(), "应用业务提示"));
        }

    }

}
