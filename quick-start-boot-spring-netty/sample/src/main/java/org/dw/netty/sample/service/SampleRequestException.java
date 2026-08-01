package org.dw.netty.sample.service;

import java.util.Map;

/**
 * 示例请求异常。
 * <p>
 * 用于在 Sample 业务编排层返回可直接映射为 400 的错误响应体。
 */
public class SampleRequestException extends RuntimeException {

    private final Map<String, Object> responseBody;

    public SampleRequestException(Map<String, Object> responseBody) {
        // 直接把 responseBody 作为异常携带信息，方便 ControllerAdvice 原样映射成 HTTP 400 响应。
        super(String.valueOf(responseBody.getOrDefault("error", "请求不合法")));
        this.responseBody = Map.copyOf(responseBody);
    }

    public Map<String, Object> getResponseBody() {
        return responseBody;
    }

}
