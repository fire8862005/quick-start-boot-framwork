package org.dw.netty.core.protocol.support;

import org.springframework.core.Ordered;

import quick.start.boot.core.utils.ClassUtil;

/**
 * 泛型 Mapper 接口，用于将 Protobuf 消息转换为领域对象。
 * 所有实现类必须标注 @Component 以被 Spring 扫描。
 *
 * @param <R> Protobuf 消息类型（必须是 GeneratedMessageV3 子类）
 * @param <S> 领域消息类型（建议继承 Message）
 */
public interface ProtobufMessageMapper<R, S> extends Ordered {
    /**
     * 将 Protobuf 消息转换为领域对象。
     *
     * @param protobuf Protobuf 消息
     * @return 映射后的领域对象
     */
    S map(R protobuf);

    /**
     * 当前责任链组件是否执行
     *
     * @return 当前责任链组件节点是否执行。true:执行、false:不执行
     */
    boolean match(R message);

    /**
     * 责任链组件标识
     *
     * @return
     */
    String mark();

    default Class<R> getInBoundMessageType() {
        return ClassUtil.getActualType(this, ProtobufMessageMapper.class, "R");
    }

    default Class<R> getOutBoundMessageType() {
        return ClassUtil.getActualType(this, ProtobufMessageMapper.class, "S");
    }
}