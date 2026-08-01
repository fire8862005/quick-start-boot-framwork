package org.dw.netty.benchmark.app;

import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.api.processor.AbstractRequestProcessor;
import org.dw.netty.api.message.StringMessage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.channel.ChannelHandlerContext;

/**
 * benchmark 消息处理器配置。
 * <p>
 * 通过 `benchmark.mode` 与 `netty.protocol.name` 决定启用哪组最小处理器。
 */
@Configuration(proxyBeanMethods = false)
public class BenchmarkProcessorConfiguration {

    @Bean
    @ConditionalOnExpression("'${netty.protocol.name}' == 'json' && '${benchmark.mode}' == 'command'")
    AbstractCommandProcessor<JsonBenchmarkCommandMessage> jsonBenchmarkCommandProcessor() {
        return new AbstractCommandProcessor<>() {
            @Override
            protected void doHandle(ChannelHandlerContext ctx, JsonBenchmarkCommandMessage message) {
            }
        };
    }

    @Bean
    @ConditionalOnExpression("'${netty.protocol.name}' == 'json' && '${benchmark.mode}' == 'request'")
    AbstractRequestProcessor<JsonBenchmarkRequestMessage, BenchmarkAckMessage> jsonBenchmarkRequestProcessor() {
        return new AbstractRequestProcessor<>() {
            @Override
            protected BenchmarkAckMessage doProcessRequest(ChannelHandlerContext ctx,
                    JsonBenchmarkRequestMessage request) {
                BenchmarkAckMessage response = new BenchmarkAckMessage();
                response.setRequestId(request.getId());
                response.setPayloadSize(request.getPayload() == null ? 0 : request.getPayload().length());
                return response;
            }
        };
    }

    @Bean
    @ConditionalOnExpression("'${netty.protocol.name}' == 'string' && '${benchmark.mode}' == 'command'")
    AbstractCommandProcessor<StringMessage> stringBenchmarkCommandProcessor() {
        return new AbstractCommandProcessor<>() {
            @Override
            protected void doHandle(ChannelHandlerContext ctx, StringMessage message) {
            }

            @Override
            public Class<StringMessage> getMessageType() {
                return StringMessage.class;
            }
        };
    }

    @Bean
    @ConditionalOnExpression("'${netty.protocol.name}' == 'string' && '${benchmark.mode}' == 'request'")
    AbstractRequestProcessor<StringMessage, BenchmarkAckMessage> stringBenchmarkRequestProcessor() {
        return new AbstractRequestProcessor<>() {
            @Override
            protected BenchmarkAckMessage doProcessRequest(ChannelHandlerContext ctx, StringMessage request) {
                BenchmarkAckMessage response = new BenchmarkAckMessage();
                response.setRequestId(request.getId());
                response.setPayloadSize(request.getContent() == null ? 0 : request.getContent().length());
                return response;
            }

            @Override
            public Class<StringMessage> getMessageType() {
                return StringMessage.class;
            }
        };
    }

}
