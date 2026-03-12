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
import org.dw.netty.common.protocol.CompositeProtocolDetectionStrategy;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.handle.in.ProtobufToMessageConverter;
import org.dw.netty.core.handle.in.ProtobufTraceIdExtractor;
import org.dw.netty.core.handle.in.RawBinaryMessageHandler;
import org.dw.netty.core.message.MessageProto;
import org.dw.netty.core.protocol.ProtocolConfiguratorFactory;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.ProtocolDetectionDispatcher;
import org.dw.netty.core.protocol.ProtocolDetectionHandlerFactory;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;
import org.dw.netty.core.protocol.ProtocolPipelineConfigurator;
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
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 协议配置器配置类
 * <p>
 * 展示如何使用 ProtocolConfiguratorFactory 创建自定义协议配置器。
 * 这是一个配置类，展示了如何简化用户自定义协议配置器的创建过程。
 *
 * @author praying
 * @date 2024/07/25
 */
@Slf4j
@Configuration
public class ProtocolConfiguratorConfiguration {

    /**
     * 协议检测处理器工厂
     * <p>
     * 用于创建协议检测处理器的工厂Bean。
     * 每次需要创建新的处理器时，都会调用此工厂的createHandler方法。
     *
     * @param nettyProperties 配置属性
     * @param compositeProtocolDetectionStrategy 组合协议检测策略
     * @param configuratorRegistry 协议配置器注册中心
     * @return 协议检测处理器工厂
     */
    @Bean
    @ConditionalOnProperty(prefix = "netty.selector", name = "enabled", havingValue = "true")
    public ProtocolDetectionHandlerFactory protocolDetectionHandlerFactory(
            NettyProperties nettyProperties,
            CompositeProtocolDetectionStrategy compositeProtocolDetectionStrategy,
            ProtocolConfiguratorRegistry configuratorRegistry) {

        // 从配置中获取协议检测的相关设置
        int maxDetectionBytes = nettyProperties.getSelector() != null ?
                nettyProperties.getSelector().getMaxDetectionBytes() : 1024;

        String defaultProtocol = nettyProperties.getProtocol() != null ?
                nettyProperties.getProtocol() : ProtocolNames.STRING_V1;

        log.info("使用组合协议检测策略创建处理器工厂: {}", compositeProtocolDetectionStrategy.getName());

        // 返回一个工厂，使用组合策略创建处理器
        return () -> {
            try {
                return new ProtocolDetectionDispatcher(
                        compositeProtocolDetectionStrategy,
                        configuratorRegistry,
                        maxDetectionBytes,
                        defaultProtocol);
            } catch (Exception e) {
                log.error("创建协议检测处理器失败: {}", e.getMessage());
                throw new RuntimeException("创建协议检测处理器失败", e);
            }
        };
    }

    /**
     * 创建 HTTP 管理协议配置器
     */
    @Bean
    @ConditionalOnMissingBean(name = "httpProtocolConfigurator")
    @ConditionalOnNettyProtocol(ProtocolNames.HTTP)
    public ProtocolPipelineConfigurator httpProtocolConfigurator(
            ProtocolConfiguratorFactory factory,
            HttpTraceIdExtractor httpTraceIdExtractor,
            HttpServerHandler httpServerHandler) {

        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            @Override
            public String getProtocolName() {
                return ProtocolNames.HTTP;
            }

            @Override
            public ProtocolMessageExchangePattern getMessageExchangePattern() {
                return ProtocolMessageExchangePattern.NATIVE;
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline,
                                                 ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 1. HTTP编解码器 - 处理HTTP请求和响应
                helper.addHandler(pipeline, "httpCodec", new HttpServerCodec());

                // 2. HTTP消息聚合器 - 将分段的HTTP消息聚合成完整的请求/响应
                // 最大内容长度设置为1MB，可以根据需要调整
                helper.addHandler(pipeline, "httpAggregator", new HttpObjectAggregator(1024 * 1024));

                // 3. HTTP tracId处理器
                helper.addHandler(pipeline, "httpTraceIdExtractor", httpTraceIdExtractor);

                // 4. HTTP管理处理器（兜底返回管理响应，不进入统一业务消息模型）
                helper.addHandler(pipeline, "httpServerHandler", httpServerHandler);
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline,
                                                  ProtocolConfiguratorFactory.HandlerHelper helper) {
                // HTTP响应由HttpServerCodec处理，无需额外的出站处理器
                log.debug("HTTP协议不需要额外的出站处理器");
            }
        });
    }


    /**
     * 创建字符串协议配置器
     */
    @Bean
    @ConditionalOnMissingBean(name = "stringProtocolConfigurator")
    @ConditionalOnNettyProtocol(ProtocolNames.STRING_V1)
    public ProtocolPipelineConfigurator stringProtocolConfigurator(ProtocolConfiguratorFactory factory,
                                                                   StringToMessageDecoder stringToMessageDecoder,
                                                                   StringTraceIdExtractor stringTraceIdExtractor,
                                                                   MessageToStringEncoder messageToStringEncoder,
                                                                   StringEncoder stringEncoder) {
        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {

            @Override
            public String getProtocolName() {
                return ProtocolNames.STRING_V1;
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline,
                                                 ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 1. 分帧器 - 使用 Netty 预置的换行符分帧器
                helper.addHandler(pipeline, "frameDecoder",
                        new DelimiterBasedFrameDecoder(8192, Delimiters.lineDelimiter()));
                // 3. 消息转换器
                helper.addHandler(pipeline, "stringToMessageDecoder", stringToMessageDecoder);
                // 4. 消息链路日志记录
                helper.addHandler(pipeline, "stringTraceIdExtractor", stringTraceIdExtractor);
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline,
                                                  ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 1. 字符串编码器
                helper.addHandler(pipeline, "stringEncoder", stringEncoder);
                // 2. 消息转字符串编码器
                helper.addHandler(pipeline, "messageToStringEncoder", messageToStringEncoder);
            }
        });
    }
    
    /**
     * 创建JSON协议配置器
     */
    @Bean
    @ConditionalOnMissingBean(name = "jsonProtocolConfigurator")
    @ConditionalOnNettyProtocol(ProtocolNames.JSON_V1)
    public ProtocolPipelineConfigurator jsonProtocolConfigurator(ProtocolConfiguratorFactory factory,
                                                                 JsonToMessageDecoder jsonToMessageDecoder,
                                                                 StringDecoder stringDecoder,
                                                                 JsonTraceIdExtractor jsonTraceIdExtractor,
                                                                 MessageToJsonEncoder messageToJsonEncoder) {
        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {

            private final LengthFieldPrepender lengthFieldPrepender = new LengthFieldPrepender(4);
            
            @Override
            public String getProtocolName() {
                return ProtocolNames.JSON_V1;
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline,
                                                 ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 1. 分帧器 - 最大帧长1MB，长度字段偏移量0，长度字段4个字节
                helper.addHandler(pipeline, "frameDecoder",
                        new LengthFieldBasedFrameDecoder(1024 * 1024, 0, 4, 0, 4));

                // 2. ByteBuf → String (UTF-8)
                helper.addHandler(pipeline, "stringDecoder", stringDecoder);

                // 3. 消息转换器(String → Message) - 为每个Channel转换消息实例
                helper.addHandler(pipeline, "jsonToMessageDecoder", jsonToMessageDecoder);
                // 4. 消息链路日志记录
                helper.addHandler(pipeline, "jsonTraceIdExtractor", jsonTraceIdExtractor);
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline,
                                                  ProtocolConfiguratorFactory.HandlerHelper helper) {

                // 1. 消息转JSON编码器(Message → String (or ByteBuf))
                helper.addHandler(pipeline, "messageToJsonEncoder", messageToJsonEncoder);

                // 2. 如果 messageToJsonEncoder 输出的是 String，则需要 StringEncoder
                //    如果它直接输出 ByteBuf，则跳过此步
                // helper.addHandler(pipeline, "stringEncoder", new StringEncoder(StandardCharsets.UTF_8));
                // 2. 长度字段(4 字节)添加器
                helper.addHandler(pipeline, "lengthFieldPrepender", lengthFieldPrepender);
            }
        });
    }

    /**
     * 创建protobuf协议配置器
     */
    @Bean
    @ConditionalOnMissingBean(name = "protobufProtocolConfigurator")
    @ConditionalOnNettyProtocol(ProtocolNames.PROTOBUF)
    public ProtocolPipelineConfigurator protobufProtocolConfigurator(
            ProtocolConfiguratorFactory factory,
            ProtobufTraceIdExtractor traceIdExtractor,
            ProtobufToMessageConverter converter) {

        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            @Override
            public String getProtocolName() {
                return ProtocolNames.PROTOBUF;
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline,
                                                 ProtocolConfiguratorFactory.HandlerHelper helper) {
                helper.addHandler(pipeline, "frameDecoder",
                        new LengthFieldBasedFrameDecoder(1024 * 1024, 2, 4, 0, 6));
                helper.addHandler(pipeline, "protobufDecoder",
                        new ProtobufDecoder(MessageProto.MessageEnvelope.getDefaultInstance()));
                helper.addHandler(pipeline, "protobufTraceIdExtractor", traceIdExtractor);
                helper.addHandler(pipeline, "protobufConverter", converter);
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline,
                                                  ProtocolConfiguratorFactory.HandlerHelper helper) {
                helper.addHandler(pipeline, "protobufEncoder", new ProtobufMagicEncoder());
            }
        });
    }

    /**
     * 创建binary协议配置器
     */
    @Bean
    @ConditionalOnMissingBean(name = "rawBinaryProtocolConfigurator")
    @ConditionalOnNettyProtocol(ProtocolNames.RAW_BINARY)
    public ProtocolPipelineConfigurator rawBinaryProtocolConfigurator(
            ProtocolConfiguratorFactory factory) {

        return factory.create(new ProtocolConfiguratorFactory.ProtocolConfigurator() {
            @Override
            public String getProtocolName() {
                return ProtocolNames.RAW_BINARY;
            }

            @Override
            public ProtocolMessageExchangePattern getMessageExchangePattern() {
                return ProtocolMessageExchangePattern.NATIVE;
            }

            @Override
            public void configureInboundHandlers(ChannelPipeline pipeline,
                                                 ProtocolConfiguratorFactory.HandlerHelper helper) {
                // 使用自定义 Decoder（不依赖 LengthFieldBasedFrameDecoder）
                helper.addHandler(pipeline, "rawBinaryDecoder", new RawBinaryDecoder());

                // 可选：添加业务 Handler，将 byte[] 转为领域对象
                helper.addHandler(pipeline, "rawBinaryMessageHandler", new RawBinaryMessageHandler());
            }

            @Override
            public void configureOutboundHandlers(ChannelPipeline pipeline,
                                                  ProtocolConfiguratorFactory.HandlerHelper helper) {
                helper.addHandler(pipeline, "rawBinaryEncoder", new RawBinaryEncoder());
            }
        });
    }
} 