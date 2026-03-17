package org.dw.netty.core.config;

import org.dw.netty.common.codec.JsonToMessageDecoder;
import org.dw.netty.common.codec.MessageToJsonEncoder;
import org.dw.netty.common.codec.MessageToStringEncoder;
import org.dw.netty.common.codec.ProtobufMagicEncoder;
import org.dw.netty.common.codec.RawBinaryDecoder;
import org.dw.netty.common.codec.RawBinaryEncoder;
import org.dw.netty.common.codec.StringToMessageDecoder;
import org.dw.netty.common.condition.ConditionalOnNettyProtocol;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.handle.in.HttpServerHandler;
import org.dw.netty.common.handle.in.HttpTraceIdExtractor;
import org.dw.netty.common.handle.in.JsonTraceIdExtractor;
import org.dw.netty.common.handle.in.StringTraceIdExtractor;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.handle.in.RawBinaryToMessageConverter;
import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.netty.core.protocol.ProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.defaults.AbstractBinaryProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractHttpProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractJsonProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractProtobufProtocolDefinition;
import org.dw.netty.core.protocol.defaults.AbstractStringProtocolDefinition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.Delimiters;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.protobuf.ProtobufDecoder;
import io.netty.handler.codec.string.LineEncoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;

/**
 * 默认协议定义配置。
 * <p>
 * 框架内置 `http`、`string`、`json`、`protobuf`、`binary` 五个协议定义，
 * 应用层默认直接使用；仅当默认实现不满足需求时，再通过相同 Bean 名覆盖。
 */
@Configuration
public class ProtocolDefinitionConfiguration {

    @Bean(name = "httpProtocolDefinition")
    @ConditionalOnMissingBean(name = "httpProtocolDefinition")
    @ConditionalOnProperty(prefix = "netty", name = "protocol", havingValue = ProtocolNames.HTTP)
    public ProtocolDefinition httpProtocolDefinition(
            HttpTraceIdExtractor httpTraceIdExtractor,
            HttpServerHandler httpServerHandler) {
        return new AbstractHttpProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                // HTTP 走典型的 codec + aggregator + trace + handler 顺序。
                addHandler(pipeline, "httpCodec", new HttpServerCodec());
                addHandler(pipeline, "httpAggregator", new HttpObjectAggregator(1024 * 1024));
                addHandler(pipeline, "httpTraceIdExtractor", httpTraceIdExtractor);
                addHandler(pipeline, "httpServerHandler", httpServerHandler);
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
            }
        };
    }

    @Bean(name = "stringProtocolDefinition")
    @ConditionalOnMissingBean(name = "stringProtocolDefinition")
    @ConditionalOnProperty(prefix = "netty", name = "protocol", havingValue = ProtocolNames.STRING, matchIfMissing = true)
    public ProtocolDefinition stringProtocolDefinition(
            StringDecoder stringDecoder,
            StringToMessageDecoder stringToMessageDecoder,
            StringTraceIdExtractor stringTraceIdExtractor,
            MessageToStringEncoder messageToStringEncoder,
            LineEncoder lineEncoder) {
        return new AbstractStringProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                // string 协议用换行做分帧，因此先 frameDecoder，再把文本映射成统一 Message。
                addHandler(pipeline, "frameDecoder", new DelimiterBasedFrameDecoder(8192, Delimiters.lineDelimiter()));
                addHandler(pipeline, "stringDecoder", stringDecoder);
                addHandler(pipeline, "stringToMessageDecoder", stringToMessageDecoder);
                addHandler(pipeline, "stringTraceIdExtractor", stringTraceIdExtractor);
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                addHandler(pipeline, "lineEncoder", lineEncoder);
                addHandler(pipeline, "messageToStringEncoder", messageToStringEncoder);
            }
        };
    }

    @Bean(name = "jsonProtocolDefinition")
    @ConditionalOnMissingBean(name = "jsonProtocolDefinition")
    @ConditionalOnProperty(prefix = "netty", name = "protocol", havingValue = ProtocolNames.JSON)
    public ProtocolDefinition jsonProtocolDefinition(
            JsonToMessageDecoder jsonToMessageDecoder,
            StringDecoder stringDecoder,
            JsonTraceIdExtractor jsonTraceIdExtractor,
            MessageToJsonEncoder messageToJsonEncoder) {
        return new AbstractJsonProtocolDefinition() {
            private final LengthFieldPrepender lengthFieldPrepender = new LengthFieldPrepender(4);

            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                // JSON 协议用 4 字节长度头做分帧，避免文本协议在高并发下靠分隔符扫描。
                addHandler(pipeline, "frameDecoder", new LengthFieldBasedFrameDecoder(1024 * 1024, 0, 4, 0, 4));
                addHandler(pipeline, "stringDecoder", stringDecoder);
                addHandler(pipeline, "jsonToMessageDecoder", jsonToMessageDecoder);
                addHandler(pipeline, "jsonTraceIdExtractor", jsonTraceIdExtractor);
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                addHandler(pipeline, "lengthFieldPrepender", lengthFieldPrepender);
                addHandler(pipeline, "messageToJsonEncoder", messageToJsonEncoder);
            }
        };
    }

    @Bean(name = "protobufProtocolDefinition")
    @ConditionalOnMissingBean(name = "protobufProtocolDefinition")
    @ConditionalOnProperty(prefix = "netty", name = "protocol", havingValue = ProtocolNames.PROTOBUF)
    public ProtocolDefinition protobufProtocolDefinition(
            ProtobufTraceIdExtractor traceIdExtractor,
            ProtobufToMessageConverter converter) {
        return new AbstractProtobufProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                // protobuf 先解 envelope，再映射成统一 Message。
                addHandler(pipeline, "protobufDecoder", new ProtobufDecoder(MessageProto.MessageEnvelope.getDefaultInstance()));
                addHandler(pipeline, "protobufTraceIdExtractor", traceIdExtractor);
                addHandler(pipeline, "protobufToMessageConverter", converter);
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                addHandler(pipeline, "protobufEncoder", new ProtobufMagicEncoder());
            }
        };
    }

    @Bean(name = "binaryProtocolDefinition")
    @ConditionalOnMissingBean(name = "binaryProtocolDefinition")
    @ConditionalOnProperty(prefix = "netty", name = "protocol", havingValue = ProtocolNames.BINARY)
    public ProtocolDefinition binaryProtocolDefinition(RawBinaryToMessageConverter rawBinaryToMessageConverter) {
        return new AbstractBinaryProtocolDefinition() {
            @Override
            protected void addProtocolSpecificInboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                // binary 协议把原始字节包先交给解码器，再由 mapper 决定消息类型。
                addHandler(pipeline, "rawBinaryDecoder", new RawBinaryDecoder());
                addHandler(pipeline, "rawBinaryToMessageConverter", rawBinaryToMessageConverter);
            }

            @Override
            protected void addProtocolSpecificOutboundHandlers(ChannelPipeline pipeline, ProtocolRuntimeContext context) {
                addHandler(pipeline, "rawBinaryEncoder", new RawBinaryEncoder());
            }
        };
    }
}
