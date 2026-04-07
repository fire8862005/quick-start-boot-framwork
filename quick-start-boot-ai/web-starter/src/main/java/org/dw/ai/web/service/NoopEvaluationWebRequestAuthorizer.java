package org.dw.ai.web.service;

import org.springframework.http.HttpHeaders;

/**
 * 空实现鉴权器，适用于已由外层统一做鉴权的场景。
 */
public class NoopEvaluationWebRequestAuthorizer implements EvaluationWebRequestAuthorizer {

    @Override
    public void authorize(HttpHeaders headers) {
        // 外层已接管鉴权时，这里不重复校验。
    }

}
