package org.dw.netty.core.protocol.strategy;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.protocol.AbstractProtocolDetectionStrategy;

import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ProtobufDetectionStrategy extends AbstractProtocolDetectionStrategy {

    private static final byte MAGIC_0 = 0x50; // 'P'
    private static final byte MAGIC_1 = 0x42; // 'B'

    @Override
    public int getOrder() {
        return 30;
    }

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        if (buffer.readableBytes() < 6) return null;

        int idx = buffer.readerIndex();
        if (buffer.getByte(idx) == MAGIC_0 && buffer.getByte(idx + 1) == MAGIC_1) {
            int length = buffer.getInt(idx + 2);
            if (length > 0 && length <= 1024 * 1024) {
                log.info("检测到Protobuf协议, 长度: {} 字节", length);
                return ProtocolNames.PROTOBUF;
            }
        }
        return null;
    }
}