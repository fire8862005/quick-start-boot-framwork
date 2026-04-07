package org.dw.ai.web.service;

import org.springframework.http.HttpHeaders;

/**
 * Evaluation 调试接口请求鉴权器。
 */
public interface EvaluationWebRequestAuthorizer {

    /**
     * 校验当前请求是否允许访问 evaluation 接口。
     *
     * @param headers 请求头
     */
    void authorize(HttpHeaders headers);

}
