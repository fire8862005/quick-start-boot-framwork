package org.dw.netty.core.handle.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.netty.api.message.StringMessage;
import org.dw.netty.core.message.MessageDispatchService;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.Attribute;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import io.netty.util.concurrent.EventExecutorGroup;

class MessageDispatcherThreadModelTest {

    @Test
    void shouldDispatchBurstTrafficOnBusinessThreads() throws Exception {
        int messageCount = 64;
        String ioThreadName = Thread.currentThread().getName();
        Set<String> inboundThreads = ConcurrentHashMap.newKeySet();
        Set<String> businessThreads = ConcurrentHashMap.newKeySet();
        Set<String> mdcConnectionIds = ConcurrentHashMap.newKeySet();
        CountDownLatch handledLatch = new CountDownLatch(messageCount);
        AtomicInteger threadIndex = new AtomicInteger(1);

        MessageDispatchService messageDispatchService = mock(MessageDispatchService.class);
        when(messageDispatchService.dispatch(any(ChannelHandlerContext.class), any(StringMessage.class)))
            .thenAnswer(invocation -> {
                businessThreads.add(Thread.currentThread().getName());
                mdcConnectionIds.add(MDC.get("connectionId"));
                handledLatch.countDown();
                return true;
            });

        EventExecutorGroup businessGroup = new DefaultEventExecutorGroup(2, runnable -> {
            Thread thread = new Thread(runnable);
            thread.setDaemon(true);
            thread.setName("netty-business-test-" + threadIndex.getAndIncrement());
            return thread;
        });

        EmbeddedChannel channel = new EmbeddedChannel();
        Attribute<String> connectionAttribute = channel.attr(org.dw.netty.api.constant.ChannelAttributes.CONNECTION_ID);
        connectionAttribute.set("conn-test-1");
        channel.pipeline().addLast("inboundMarker", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                inboundThreads.add(Thread.currentThread().getName());
                super.channelRead(ctx, msg);
            }
        });
        channel.pipeline()
            .addLast(businessGroup, "dispatcherHandler", new MessageDispatcherHandler(messageDispatchService));

        try {
            for (int index = 0; index < messageCount; index++) {
                channel.writeInbound(new StringMessage("payload-" + index));
            }

            assertThat(handledLatch.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(inboundThreads).contains(ioThreadName);
            assertThat(businessThreads).isNotEmpty();
            assertThat(businessThreads).allMatch(name -> name.startsWith("netty-business-test-"));
            assertThat(businessThreads).doesNotContain(ioThreadName);
            assertThat(mdcConnectionIds).containsOnly("conn-test-1");
            verify(messageDispatchService, times(messageCount)).dispatch(any(ChannelHandlerContext.class),
                    any(StringMessage.class));
        }
        finally {
            channel.finishAndReleaseAll();
            businessGroup.shutdownGracefully().syncUninterruptibly();
        }
    }

}
