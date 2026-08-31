package org.dw.reliablemessage.api.port;

/**
 * 消费幂等查询端口。
 */
public interface ConsumerIdempotencyStore {

    boolean isConsumed(String digest, String topic, String group);

}
