package org.dw.netty.core.protocol.strategy;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.protocol.AbstractProtocolDetectionStrategy;

import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

/**
 * JSON协议检测策略实现
 */
@Slf4j
public  class JsonDetectionStrategy extends AbstractProtocolDetectionStrategy {

    // JSON开始标记
    private static final byte JSON_OBJECT_START = '{';
    private static final byte JSON_ARRAY_START = '[';

    @Override
    public int getOrder() {
        return 30; // 较高优先级，但低于HTTP
    }

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        log.debug("尝试检测JSON协议...");

        // 如果数据不足，返回null，等待更多数据
        if (buffer.readableBytes() < 5) {  // 至少需要几个字节来判断
            log.debug("没有足够的缓冲数据进行JSON协议检测，等待更多数据");
            return null;
        }

        try {
            // 跳过可能的长度字段（4字节）
            int startIndex = buffer.readerIndex();

            // 检查是否以JSON对象或数组开始
            if (buffer.readableBytes() > 4) {
                byte fifthByte = buffer.getByte(startIndex + 4);
                if (fifthByte == JSON_OBJECT_START || fifthByte == JSON_ARRAY_START) {
                    log.info("检测到JSON协议 (带长度字段)");
                    return ProtocolNames.JSON_V1;
                }
            }

            // 检查是否直接以JSON对象或数组开始
            byte firstByte = buffer.getByte(startIndex);
            if (firstByte == JSON_OBJECT_START || firstByte == JSON_ARRAY_START) {
                log.info("检测到JSON协议 (无长度字段)");
                return ProtocolNames.JSON_V1;
            }

            // 不是JSON协议
            return null;
        } catch (Exception e) {
            log.warn("JSON协议检测异常: {}", e.getMessage());
            return null;
        }
    }
}