package org.dw.netty.api.protocol;

import org.dw.netty.api.message.Message;
import org.springframework.core.Ordered;

import quick.start.boot.core.utils.ClassUtil;

/**
 * 协议消息映射公开 SPI。
 *
 * @param <R> 协议入站对象类型
 * @param <S> 统一业务消息类型
 */
public interface ProtocolMessageMapper<R, S extends Message> extends Ordered {

    String protocolName();

    S map(R inbound);

    boolean supports(R inbound);

    String mapperKey();

    default Class<R> getInBoundMessageType() {
        return ClassUtil.getActualType(this, ProtocolMessageMapper.class, "R");
    }

    default Class<S> getOutBoundMessageType() {
        return ClassUtil.getActualType(this, ProtocolMessageMapper.class, "S");
    }

}
