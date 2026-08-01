package org.dw.netty.sample.binary;

import java.nio.charset.StandardCharsets;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.dw.netty.sample.message.ExampleMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Sample binary 协议载荷映射器。
 * <p>
 * 框架内置 binary 协议只负责解出原始 byte[]，业务侧必须通过公开 mapper 把载荷转换为统一 Message。
 */
@Component
@Profile("binary")
public class SampleBinaryPayloadMapper implements ProtocolMessageMapper<byte[], ExampleMessage> {

    /**
     * binary 默认转换器使用的公开约定 mapperKey。
     */
    static final String RAW_BINARY_PAYLOAD_MAPPER_KEY = "payload";

    @Override
    public String protocolName() {
        return ProtocolNames.BINARY;
    }

    @Override
    public String mapperKey() {
        return RAW_BINARY_PAYLOAD_MAPPER_KEY;
    }

    @Override
    public boolean supports(byte[] payload) {
        return payload != null && payload.length > 0;
    }

    @Override
    public ExampleMessage map(byte[] payload) {
        // 示例载荷格式复用 custom 示例的文本语义，突出 binary 只改变传输帧，不改变业务消息模型。
        String text = new String(payload, StandardCharsets.UTF_8);
        String[] parts = text.split("\\|", 3);
        if (parts.length != 3 || !"example".equals(parts[0])) {
            throw new IllegalArgumentException("binary 示例载荷格式错误，应为 example|<priority>|<content>");
        }

        int priority;
        try {
            priority = Integer.parseInt(parts[1]);
        }
        catch (NumberFormatException exception) {
            throw new IllegalArgumentException("binary 示例 priority 必须为整数", exception);
        }

        return new ExampleMessage(parts[2], priority);
    }

    @Override
    public int getOrder() {
        return 0;
    }

}
