package org.dw.netty.core.protocol.support;

import quick.start.boot.core.utils.ClassUtil;

/**
 * <p>AbstructProtobufMessageMapper .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2026/1/11    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2026/1/11 20:11
 * @copyright 2026, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
public abstract class AbstractProtobufMessageMapper<R, S> implements ProtobufMessageMapper<R, S>{

    /**
     * 泛型R的实际类型
     */
    protected final Class<R> inBoundMessageType;

    /**
     * 泛型S的实际类型
     */
    protected final Class<S> outBoundMessageType;

    public AbstractProtobufMessageMapper() {
        this.inBoundMessageType = ClassUtil.getActualType(this, AbstractProtobufMessageMapper.class, "R");
        this.outBoundMessageType = ClassUtil.getActualType(this, AbstractProtobufMessageMapper.class, "S");
    }

    @Override
    public Class<R> getInBoundMessageType() {
        return this.inBoundMessageType;
    }

    @Override
    public Class<S> getOutBoundMessageType() {
        return this.outBoundMessageType;
    }
}
