package org.dw.netty.core.protocol.strategy;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.protocol.AbstractProtocolDetectionStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.netty.buffer.ByteBuf;

public class RawBinaryDetectionStrategy extends AbstractProtocolDetectionStrategy {

    private static final Logger log = LoggerFactory.getLogger(RawBinaryDetectionStrategy.class);

    private static final byte MAGIC_0 = (byte) 0xB1;
    private static final byte MAGIC_1 = (byte) 0xB2;

    @Override
    public int getOrder() {
        return 40; // 优先级低于 Protobuf
    }

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        log.debug("尝试检测Raw Binary协议...");
        if (buffer.readableBytes() < 6) return null;

        int idx = buffer.readerIndex();
        if (buffer.getByte(idx) == MAGIC_0 && buffer.getByte(idx + 1) == MAGIC_1) {
            int length = buffer.getInt(idx + 2);
            if (length >= 0 && length <= 1024 * 1024) {
                log.info("检测到 Raw Binary 协议, 长度: {} 字节", length);
                return ProtocolNames.RAW_BINARY;
            }
        }
        return null;
    }
}