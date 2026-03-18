package org.dw.netty.sample.custom;

import java.nio.charset.StandardCharsets;

import org.dw.netty.api.protocol.AbstractProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolErrorContext;
import org.dw.netty.api.protocol.ProtocolMessageExchangePattern;
import org.dw.netty.api.protocol.ProtocolMessageMappingHandler;
import org.dw.netty.api.protocol.ProtocolRuntimeContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.Delimiters;
import io.netty.handler.codec.string.StringDecoder;

/**
 * Sample 自定义协议配置。
 * <p>
 * 仅在 `custom` profile 下启用，用于演示业务应用如何通过公开 SPI 新增协议定义。
 */
@Configuration(proxyBeanMethods = false)
@Profile("custom")
public class SampleCustomProtocolConfiguration {

    /**
     * 自定义协议名称。
     */
    public static final String CUSTOM_PROTOCOL = "sample-custom";

    /**
     * 自定义协议消息映射 key。
     */
    public static final String CUSTOM_LINE_MAPPER_KEY = "sample-custom-line";

    /**
     * 自定义协议定义。
     * <p>
     * 文本格式：`example|<priority>|<content>`，以换行结尾。
     */
    @Bean(name = "sampleCustomProtocolDefinition")
    public org.dw.netty.api.protocol.ProtocolDefinition sampleCustomProtocolDefinition() {
        return new AbstractProtocolDefinition(
                CUSTOM_PROTOCOL,
                ProtocolMessageExchangePattern.BUSINESS_MESSAGE,
                true) {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                // 自定义协议链路足够短，刻意保留“文本分帧 -> 字符串解码 -> 映射处理”三步，
                // 方便读者看清新增协议最小需要哪些积木。
                addHandler(pipeline, "customFrameDecoder",
                        new DelimiterBasedFrameDecoder(8192, Delimiters.lineDelimiter()));
                addHandler(pipeline, "customStringDecoder", new StringDecoder(StandardCharsets.UTF_8));
                addHandler(pipeline, "customMessageMappingHandler",
                        new ProtocolMessageMappingHandler(CUSTOM_PROTOCOL, CUSTOM_LINE_MAPPER_KEY, context));
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
            }

            @Override
            protected Object buildErrorResponse(ProtocolErrorContext context) {
                // 自定义协议自己决定错误回包格式，这里用最容易看懂的 `error|code|message` 文本。
                String response = "error|" + safe(context.errorCode()) + "|" + safe(context.errorMessage())
                        + System.lineSeparator();
                return Unpooled.copiedBuffer(response, StandardCharsets.UTF_8);
            }

            private String safe(String value) {
                return value == null ? "" : value.replace("|", "/");
            }
        };
    }
}
