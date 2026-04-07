package org.dw.ai.web.config;

/**
 * Web 调试入口的内建鉴权模式。
 */
public enum QuickAiWebAuthMode {

    /**
     * 不做内建鉴权，适用于已由外层网关或 Spring Security 统一保护的场景。
     */
    NONE,

    /**
     * 使用固定请求头 token 做轻量鉴权。
     */
    TOKEN

}
