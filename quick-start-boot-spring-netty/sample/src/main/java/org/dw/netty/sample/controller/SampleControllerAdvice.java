package org.dw.netty.sample.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.netty.sample.service.SampleRequestException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import lombok.extern.slf4j.Slf4j;

/**
 * 示例控制层异常通知器。
 * <p>
 * 统一将 Sample 业务层抛出的业务异常和非预期异常映射为 HTTP 响应，
 * 避免控制器重复编写 try/catch。
 */
@Slf4j
@RestControllerAdvice(assignableTypes = SampleController.class)
public class SampleControllerAdvice {

    /**
     * 处理示例业务请求异常。
     */
    @ExceptionHandler(SampleRequestException.class)
    public ResponseEntity<Map<String, Object>> handleSampleRequestException(SampleRequestException exception) {
        return ResponseEntity.badRequest().body(exception.getResponseBody());
    }

    /**
     * 处理控制层未预期异常。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpectedException(Exception exception) {
        log.error("处理 Sample HTTP 请求失败", exception);
        LinkedHashMap<String, Object> responseBody = new LinkedHashMap<>();
        responseBody.put("error", "服务处理失败: " + exception.getMessage());
        responseBody.put("timestamp", System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(responseBody);
    }
}
