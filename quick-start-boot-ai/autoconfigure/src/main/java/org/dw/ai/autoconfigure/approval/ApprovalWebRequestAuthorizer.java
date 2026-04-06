package org.dw.ai.autoconfigure.approval;

import org.springframework.http.HttpHeaders;

/**
 * 审批 Web 请求鉴权器。
 */
public interface ApprovalWebRequestAuthorizer {

    /**
     * 校验当前审批请求是否允许访问。
     *
     * @param headers 当前 HTTP 请求头
     */
    void authorize(HttpHeaders headers);

}
