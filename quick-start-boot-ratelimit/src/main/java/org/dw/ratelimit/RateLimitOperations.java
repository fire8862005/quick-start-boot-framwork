package org.dw.ratelimit;

/** 分布式请求限流入口；相同 resource/key 必须使用一致的规则。 */
public interface RateLimitOperations {

    RateLimitResult acquire(RateLimitRequest request);

}
