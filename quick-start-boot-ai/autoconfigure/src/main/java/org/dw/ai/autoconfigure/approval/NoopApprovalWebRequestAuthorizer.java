package org.dw.ai.autoconfigure.approval;

import org.springframework.http.HttpHeaders;

/**
 * 不做内建鉴权的审批请求鉴权器。
 */
public class NoopApprovalWebRequestAuthorizer implements ApprovalWebRequestAuthorizer {

    @Override
    public void authorize(HttpHeaders headers) {
        // 显式关闭鉴权时允许直接访问。
    }

}
