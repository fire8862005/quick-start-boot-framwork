package org.dw.netty.core.protocol.strategy;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.protocol.AbstractProtocolDetectionStrategy;

import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

/**
 * JSON协议检测策略实现
 */
@Slf4j
public class JsonDetectionStrategy extends AbstractProtocolDetectionStrategy {

    private static final byte JSON_OBJECT_START = '{';
    private static final byte JSON_ARRAY_START = '[';

    @Override
    public int getOrder() {
        return 30; // 较高优先级，但低于HTTP
    }

    @Override
    protected String detectProtocolFromBuffer(ByteBuf buffer) {
        log.debug("尝试检测JSON协议...");

        // 至少需要 5 字节：4字节长度 + 1字节JSON起始符
        if (buffer.readableBytes() < 5) {
            log.debug("缓冲区数据不足（<5字节），等待更多数据");
            return null;
        }

        try {
            if (log.isDebugEnabled()) {
                int len = Math.min(16, buffer.readableBytes());
                byte[] preview = new byte[len];
                buffer.getBytes(buffer.readerIndex(), preview);
                log.debug("Buffer preview (hex): {}", bytesToHex(preview));
            }

            int startIndex = buffer.readerIndex();

            // ✅ 只检测“带长度字段”的情况（第5个字节是 { 或 [）
            byte fifthByte = buffer.getByte(startIndex + 4);
            if (fifthByte == JSON_OBJECT_START || fifthByte == JSON_ARRAY_START) {
                // 额外验证：前4字节是否为合理长度
                int length = buffer.getInt(startIndex); // 读取大端序4字节
                if (length > 0 && length <= 1024 * 1024) { // 假设最大1MB
                    log.info("检测到JSON协议 (带长度字段), 长度: {} 字节", length);
                    return ProtocolNames.JSON_V1;
                } else {
                    log.debug("长度字段不合理 ({}), 不视为有效JSON协议", length);
                    return null;
                }
            }

            // 拒绝“无长度字段”的纯JSON
            byte firstByte = buffer.getByte(startIndex);
            if (firstByte == JSON_OBJECT_START || firstByte == JSON_ARRAY_START) {
                log.warn("检测到无长度字段的纯JSON数据，但当前仅支持带长度头的 json-v1 协议，忽略");
                // 返回 null 表示不匹配，让其他策略（如有）处理，或最终失败
                return null;
            }

            return null;
        } catch (IndexOutOfBoundsException e) {
            log.debug("缓冲区访问越界，数据可能不完整");
            return null;
        } catch (Exception e) {
            log.warn("JSON协议检测异常", e);
            return null;
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X ", b));
        }
        return sb.toString().trim(); // 移除末尾空格
    }
}