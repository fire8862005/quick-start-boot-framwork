package org.dw.netty.core.protocol.strategy;

import java.nio.charset.StandardCharsets;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.protocol.AbstractProtocolDetectionStrategy;

import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

/**
 * 字符串协议检测策略实现
 */
@Slf4j
public class StringDetectionStrategy extends AbstractProtocolDetectionStrategy {

    // 换行符特征
    private static final byte[] LINE_DELIMITERS = {'\r', '\n'};

    @Override
    public int getOrder() {
        return 50; // 中等优先级
    }

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        log.debug("尝试检测字符串协议...");

        // 如果数据不足，返回null，等待更多数据
        if (buffer.readableBytes() < 4) {  // 至少需要几个字节来判断
            log.debug("没有足够的缓冲数据进行字符串协议检测，等待更多数据");
            return null;
        }

        try {
            // 检查是否包含换行符
            boolean hasLineDelimiter = false;
            for (int i = 0; i < buffer.readableBytes() - 1; i++) {
                byte b1 = buffer.getByte(buffer.readerIndex() + i);
                byte b2 = buffer.getByte(buffer.readerIndex() + i + 1);
                if (b1 == LINE_DELIMITERS[0] && b2 == LINE_DELIMITERS[1]) {
                    hasLineDelimiter = true;
                    break;
                }
            }

            if (hasLineDelimiter) {
                // 读取部分内容用于日志
                int readableBytes = Math.min(buffer.readableBytes(), 30);
                byte[] bytes = new byte[readableBytes];
                buffer.getBytes(buffer.readerIndex(), bytes);
                String content = new String(bytes, StandardCharsets.UTF_8);

                log.info("检测到字符串协议: {}", content.trim());
                return ProtocolNames.STRING_V1;
            }

            // 不是字符串协议
            return null;
        } catch (Exception e) {
            log.warn("字符串协议检测异常: {}", e.getMessage());
            return null;
        }
    }
}