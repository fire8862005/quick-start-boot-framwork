package org.dw.netty.core.protocol.support;

import org.dw.netty.common.message.Message;
import org.springframework.core.Ordered;

import quick.start.boot.core.utils.ClassUtil;

/**
 * 统一协议消息映射器。
 * <p>
 * 用于把某种协议下的原生入站对象转换为统一业务消息，作为框架对外暴露的统一映射 SPI。
 *
 * @param <R> 协议入站对象类型
 * @param <S> 统一业务消息类型
 */
public interface ProtocolMessageMapper<R, S extends Message> extends Ordered {

    /**
     * 当前映射器所属协议名称。
     */
    String protocolName();

    /**
     * 将协议对象转换为统一业务消息。
     */
    S map(R inbound);

    /**
     * 当前映射器是否处理该入站对象。
     */
    boolean supports(R inbound);

    /**
     * 当前映射器在所属协议内的归档标识。
     */
    String mapperKey();

    default Class<R> getInBoundMessageType() {
        return ClassUtil.getActualType(this, ProtocolMessageMapper.class, "R");
    }

    default Class<S> getOutBoundMessageType() {
        return ClassUtil.getActualType(this, ProtocolMessageMapper.class, "S");
    }
}
