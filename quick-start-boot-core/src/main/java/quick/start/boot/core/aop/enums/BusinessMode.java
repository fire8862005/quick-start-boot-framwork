package quick.start.boot.core.aop.enums;

/**
     * 处理模式枚举
     */
public enum BusinessMode {
        BOTH,           // 成功和失败都处理
        SUCCESS_ONLY,   // 仅处理成功情况
        FAILURE_ONLY    // 仅处理失败情况
    }