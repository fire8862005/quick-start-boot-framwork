package org.dw.netty.sample.custom;

import org.dw.netty.api.protocol.ProtocolMessageMapper;
import org.dw.netty.sample.message.ExampleMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Sample 自定义协议文本映射器。
 * <p>
 * 把 `example|<priority>|<content>` 映射为 `ExampleMessage`。
 */
@Component
@Profile("custom")
public class SampleCustomLineMessageMapper implements ProtocolMessageMapper<String, ExampleMessage> {

    @Override
    public String protocolName() {
        return SampleCustomProtocolConfiguration.CUSTOM_PROTOCOL;
    }

    @Override
    public String mapperKey() {
        return SampleCustomProtocolConfiguration.CUSTOM_LINE_MAPPER_KEY;
    }

    @Override
    public boolean supports(String inbound) {
        return inbound != null && inbound.startsWith("example|");
    }

    @Override
    public ExampleMessage map(String inbound) {
        // 映射器只负责“文本 -> 统一业务消息”，不承担业务处理职责。
        String[] parts = inbound.split("\\|", 3);
        if (parts.length != 3) {
            throw new IllegalArgumentException("自定义协议消息格式错误，应为 example|<priority>|<content>");
        }

        int priority;
        try {
            priority = Integer.parseInt(parts[1]);
        }
        catch (NumberFormatException exception) {
            throw new IllegalArgumentException("自定义协议 priority 必须为整数", exception);
        }

        return new ExampleMessage(parts[2], priority);
    }

    @Override
    public int getOrder() {
        return 0;
    }

}
