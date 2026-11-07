package quick.start.boot.web;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import quick.start.boot.core.exception.BaseException;
import quick.start.boot.core.exception.BusinessException;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;

/**
 * 低优先级的 MVC 兜底处理器，业务可用更高优先级的 Advice 覆盖特定异常。
 */
@RestControllerAdvice
@Order()
@ConditionalOnProperty(prefix = "quick.start.boot.web.exception-handling", name = "enabled", havingValue = "true")
public class GlobalWebExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalWebExceptionHandler.class);

    // 5xxx 为 HTTP 框架错误号段，后三位沿用标准状态码，例如 400 -> 5400。
    private static final int HTTP_ERROR_CODE_BASE = 5000;

    private static final Map<Integer, String> STATUS_MESSAGES = Map.ofEntries(Map.entry(400, "请求参数不正确"),
            Map.entry(401, "请先完成身份认证"), Map.entry(403, "无权访问该资源"), Map.entry(404, "请求的资源不存在"),
            Map.entry(405, "不支持该请求方法"), Map.entry(406, "不支持该响应媒体类型"), Map.entry(409, "请求与当前资源状态冲突"),
            Map.entry(413, "上传内容过大"), Map.entry(415, "不支持该请求媒体类型"), Map.entry(429, "请求过于频繁"),
            Map.entry(503, "服务暂时不可用"));

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Object> handleBusinessException(BusinessException exception, WebRequest request) {
        return handleExceptionInternal(exception, ApiResponse.failure(exception.getErrorCode(), exception.getMessage()),
                new HttpHeaders(), HttpStatus.OK, request);
    }

    @ExceptionHandler(BaseException.class)
    public ResponseEntity<Object> handleBaseException(BaseException exception, WebRequest request) {
        return handleExceptionInternal(exception, ApiResponse.failure(exception.getErrorCode(), "服务器内部错误"),
                new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException exception,
            WebRequest request) {
        // AOP 方法校验的输入与返回值失败都使用同一种异常，返回值失败属于服务端缺陷。
        boolean returnValueViolation = exception.getConstraintViolations()
            .stream()
            .anyMatch(violation -> StreamSupport.stream(violation.getPropertyPath().spliterator(), false)
                .anyMatch(node -> node.getKind() == ElementKind.RETURN_VALUE));
        HttpStatus status = returnValueViolation ? HttpStatus.INTERNAL_SERVER_ERROR : HttpStatus.BAD_REQUEST;
        return handleExceptionInternal(exception, null, new HttpHeaders(), status, request);
    }

    // Spring 6 的父处理器覆盖 MethodArgumentNotValidException，但不再处理普通 BindException。
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Object> handleBindingException(BindException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpectedException(Exception exception, WebRequest request) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = exception;
        // 沿用 Spring 从外到内解析声明状态的语义，identity 集合避免循环 cause 链阻塞请求。
        while (current instanceof Exception) {
            if (!visited.add(current)) {
                break;
            }
            if (current instanceof ErrorResponse errorResponse) {
                return handleExceptionInternal(exception, null, errorResponse.getHeaders(),
                        errorResponse.getStatusCode(), request);
            }
            ResponseStatus responseStatus = AnnotatedElementUtils.findMergedAnnotation(current.getClass(),
                    ResponseStatus.class);
            if (responseStatus != null) {
                return handleExceptionInternal(exception, null, new HttpHeaders(), responseStatus.code(), request);
            }
            current = current.getCause();
        }
        return handleExceptionInternal(exception, null, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("HTTP 请求处理失败，status={}", status.value(), exception);
        }
        // Spring 的 ProblemDetail、异常原始消息和校验拒绝值都不能越过统一返回边界。
        Object responseBody = body instanceof ApiResponse<?> ? body
                : ApiResponse.failure(Integer.toString(HTTP_ERROR_CODE_BASE + status.value()), statusMessage(status));
        return super.handleExceptionInternal(exception, responseBody, headers, status, request);
    }

    private static String statusMessage(HttpStatusCode status) {
        return STATUS_MESSAGES.getOrDefault(status.value(), status.is5xxServerError() ? "服务器内部错误" : "请求处理失败");
    }

}
