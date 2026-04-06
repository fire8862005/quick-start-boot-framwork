package org.dw.ai.autoconfigure.approval;

/**
 * 审批 Web 入口鉴权模式。
 */
public enum ApprovalWebAuthMode {

    /**
     * 不做内建鉴权，通常只建议在本地调试或由外层网关统一兜底时使用。
     */
    NONE,

    /**
     * 通过固定请求头 token 做轻量鉴权。
     */
    TOKEN

}
