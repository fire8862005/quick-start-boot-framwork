package org.dw.netty.benchmark.micro;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.core.message.MessageDispatchService;
import org.dw.netty.core.message.MessageProcessorRegistry;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.Delimiters;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.util.CharsetUtil;

/**
 * string 解码 + 分发微基准。
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
public class StringDecodeDispatchBenchmark {

    private EmbeddedChannel channel;
    private byte[] payload;

    @Setup(Level.Trial)
    public void setup() {
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        registry.register(new AbstractCommandProcessor<org.dw.netty.common.message.StringMessage>() {
            @Override
            protected void doHandle(ChannelHandlerContext ctx, org.dw.netty.common.message.StringMessage message) {
            }

            @Override
            public Class<org.dw.netty.common.message.StringMessage> getMessageType() {
                return org.dw.netty.common.message.StringMessage.class;
            }
        });
        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        channel = new EmbeddedChannel(
                new DelimiterBasedFrameDecoder(8192, Delimiters.lineDelimiter()),
                new StringDecoder(CharsetUtil.UTF_8),
                new org.dw.netty.common.codec.StringToMessageDecoder(),
                new ChannelInboundHandlerAdapter() {
                    @Override
                    public void channelRead(ChannelHandlerContext ctx, Object msg) {
                        dispatchService.dispatch(ctx, (org.dw.netty.common.message.Message) msg);
                    }
                });
        payload = ("benchmark-string-payload" + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
    }

    @Benchmark
    public boolean decodeAndDispatch() {
        return channel.writeInbound(Unpooled.wrappedBuffer(payload.clone()));
    }
}
