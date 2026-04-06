package org.dw.ai.autoconfigure.approval;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * 基于固定请求头 token 的审批请求鉴权器。
 */
public class TokenApprovalWebRequestAuthorizer implements ApprovalWebRequestAuthorizer {

    private final String headerName;

    private final String expectedToken;

    public TokenApprovalWebRequestAuthorizer(String headerName, String expectedToken) {
        this.headerName = headerName;
        this.expectedToken = expectedToken;
    }

    @Override
    public void authorize(HttpHeaders headers) {
        String actualToken = headers.getFirst(this.headerName);
        if (!StringUtils.hasText(actualToken) || !this.expectedToken.equals(actualToken)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "审批接口鉴权失败");
        }
    }

}
