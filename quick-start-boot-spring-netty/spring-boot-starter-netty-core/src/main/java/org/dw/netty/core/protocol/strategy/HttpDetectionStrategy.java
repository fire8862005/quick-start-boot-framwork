package org.dw.netty.core.protocol.strategy;

import java.nio.charset.StandardCharsets;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.protocol.AbstractProtocolDetectionStrategy;

import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

/**
 * HTTP协议检测策略
 * <p>
 * 检测传入的数据是否符合HTTP协议格式。
 * 通过检查请求的前几个字节，判断是否包含HTTP方法（GET、POST等）。
 *
 * @author praying
 * @date 2024/07/27
 */
@Slf4j
public class HttpDetectionStrategy extends AbstractProtocolDetectionStrategy {

    // HTTP方法列表
    private static final String[] HTTP_METHODS = {
            "GET ", "POST", "PUT ", "HEAD", "DELE", "OPTI", "PATC", "TRAC"
    };

    @Override
    public int getOrder() {
        return 10; // 高优先级，应该在字符串协议检测之前
    }

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        log.debug("尝试检测HTTP协议...");

        // 如果数据不足，返回null，等待更多数据
        if (buffer.readableBytes() < 4) {
            log.debug("没有足够的缓冲数据进行HTTP协议检测，等待更多数据");
            return null;
        }

        try {
            // 读取前5个字节用于检测HTTP方法
            int readableBytes = Math.min(buffer.readableBytes(), 5);
            byte[] bytes = new byte[readableBytes];
            buffer.getBytes(buffer.readerIndex(), bytes);
            String content = new String(bytes, StandardCharsets.UTF_8);

            // 检查是否以HTTP方法开头
            for (String method : HTTP_METHODS) {
                if (content.startsWith(method)) {
                    log.info("检测到HTTP协议: {}", content.trim());
                    return ProtocolNames.HTTP;
                }
            }

            // 检查是否是HTTP响应
            if (content.startsWith("HTTP")) {
                log.info("检测到HTTP协议(响应): {}", content.trim());
                return ProtocolNames.HTTP;
            }

            // 不是HTTP协议
            return null;
        } catch (Exception e) {
            log.warn("HTTP协议检测异常: {}", e.getMessage());
            return null;
        }
    }
}