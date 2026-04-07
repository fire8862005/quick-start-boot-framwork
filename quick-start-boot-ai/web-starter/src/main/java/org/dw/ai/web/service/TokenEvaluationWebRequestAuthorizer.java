package org.dw.ai.web.service;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * 基于固定请求头 token 的 evaluation 调试接口鉴权器。
 */
public class TokenEvaluationWebRequestAuthorizer implements EvaluationWebRequestAuthorizer {

    private final String headerName;

    private final String expectedToken;

    public TokenEvaluationWebRequestAuthorizer(String headerName, String expectedToken) {
        this.headerName = headerName;
        this.expectedToken = expectedToken;
    }

    @Override
    public void authorize(HttpHeaders headers) {
        String actualToken = headers.getFirst(this.headerName);
        if (!StringUtils.hasText(actualToken) || !this.expectedToken.equals(actualToken)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "evaluation 接口鉴权失败");
        }
    }

}
