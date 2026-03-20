package org.dw.reliablemessage.pulsar.api.spec;

/**
 * Pulsar 订阅类型设计枚举。
 */
public enum PulsarSubscriptionType {
    EXCLUSIVE,
    SHARED,
    FAILOVER,
    KEY_SHARED
}
