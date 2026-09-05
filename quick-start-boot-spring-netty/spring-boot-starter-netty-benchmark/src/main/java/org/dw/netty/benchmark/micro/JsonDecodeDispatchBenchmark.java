package org.dw.netty.benchmark.micro;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.benchmark.app.JsonBenchmarkCommandMessage;
import org.dw.netty.api.json.NettyJsonObjectMapperFactory;
import org.dw.netty.api.processor.AbstractCommandProcessor;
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
import org.dw.netty.api.context.MessageContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.util.CharsetUtil;

/**
 * json 解码 + 分发微基准。
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
public class JsonDecodeDispatchBenchmark {

    private EmbeddedChannel channel;

    private byte[] payload;

    @Setup(Level.Trial)
    public void setup() {
        ObjectMapper objectMapper = NettyJsonObjectMapperFactory.createDefaultMapper();
        MessageProcessorRegistry registry = new MessageProcessorRegistry();
        registry.register(new AbstractCommandProcessor<JsonBenchmarkCommandMessage>() {
            @Override
            protected void doHandle(MessageContext context, JsonBenchmarkCommandMessage message) {
            }
        });
        MessageDispatchService dispatchService = new MessageDispatchService(registry);
        channel = new EmbeddedChannel(new LengthFieldBasedFrameDecoder(1024 * 1024, 0, 4, 0, 4),
                new StringDecoder(CharsetUtil.UTF_8), new org.dw.netty.common.codec.JsonToMessageDecoder(objectMapper),
                new ChannelInboundHandlerAdapter() {
                    @Override
                    public void channelRead(ChannelHandlerContext ctx, Object msg) {
                        dispatchService.dispatch(ctx, (org.dw.netty.api.message.Message) msg);
                    }
                });
        String json = "{\"messageType\":\"jsonBenchmarkCommand\",\"payload\":\"benchmark\"}";
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(4 + body.length);
        buffer.putInt(body.length);
        buffer.put(body);
        payload = buffer.array();
    }

    @Benchmark
    public boolean decodeAndDispatch() {
        return channel.writeInbound(Unpooled.wrappedBuffer(payload.clone()));
    }

}
