package org.dw.reliablemessage.api.port;

import java.util.Set;

/**
 * 声明消费存储 Adapter 的一致性域和能力集合。
 * <p>
 * 该接口只用于装配期校验，不提供任何存储操作，也不替代消费存储窄 port。
 */
public interface ConsumerStorageAdapter {

    /**
     * 返回一致性域标识。同一复合状态迁移组内的能力必须返回相同标识。
     */
    String providerId();

    /**
     * 返回当前 Adapter 实际实现的消费存储能力。
     */
    Set<ConsumerStorageCapability> capabilities();

}
