package org.dw.cache.aop.annotation;

public enum VersionStrategyType {
    FIXED,        // 业务传入 version 字段
    TIMESTAMP,    // 使用当前时间戳生成版本
    INCREMENT     // 使用分布式自增生成版本
}

