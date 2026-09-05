package org.dw.netty.benchmark.micro;

import java.util.concurrent.TimeUnit;

import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.netty.channel.ChannelHandlerContext;
import org.dw.netty.api.context.MessageContext;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * 统一消息分发服务微基准。
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
public class MessageDispatchServiceBenchmark {

    private MessageDispatchService messageDispatchService;

    private ChannelHandlerContext channelHandlerContext;

    private BenchmarkDispatchMessage benchmarkDispatchMessage;

    private EmbeddedChannel embeddedChannel;

    @Setup
    public void setup() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        registry.register(new AbstractCommandProcessor<BenchmarkDispatchMessage>() {
            @Override
            protected void doHandle(MessageContext context, BenchmarkDispatchMessage message) {
            }
        });
        messageDispatchService = new MessageDispatchService(registry);
        benchmarkDispatchMessage = new BenchmarkDispatchMessage();
        embeddedChannel = new EmbeddedChannel();
        channelHandlerContext = embeddedChannel.pipeline().firstContext();
    }

    @Benchmark
    public boolean dispatch() {
        return messageDispatchService.dispatch(channelHandlerContext, benchmarkDispatchMessage);
    }

    private static final class BenchmarkDispatchMessage extends org.dw.netty.api.message.AbstractMessage {

    }

}
