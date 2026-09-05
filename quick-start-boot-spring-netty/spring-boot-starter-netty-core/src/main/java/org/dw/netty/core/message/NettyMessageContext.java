package org.dw.netty.core.message;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.netty.api.constant.ChannelAttributes;
import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;

import io.netty.channel.ChannelHandlerContext;

/**
 * 基于当前 Netty 通道实现业务消息上下文。
 */
public final class NettyMessageContext implements MessageContext {

    private final ChannelHandlerContext delegate;

    public NettyMessageContext(ChannelHandlerContext delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
    }

    @Override
    public String connectionId() {
        return delegate.channel().attr(ChannelAttributes.CONNECTION_ID).get();
    }

    @Override
    public String protocolName() {
        return delegate.channel().attr(ChannelAttributes.PROTOCOL_TYPE).get();
    }

    @Override
    public CompletionStage<SendResult> reply(Message message) {
        Objects.requireNonNull(message, "message must not be null");
        String target = connectionId();
        SendResultPromise promise = new SendResultPromise(delegate.channel());
        CompletableFuture<SendResult> result = new CompletableFuture<>();
        promise.addListener(future -> {
            if (promise.rejected()) {
                result.complete(SendResult.failed(target, SendTargetType.CONNECTION, SendRoute.LOCAL,
                        SendStatus.REJECTED, promise.rejectionReason()));
            }
            else if (future.isSuccess()) {
                result.complete(SendResult.succeeded(target, SendTargetType.CONNECTION, SendRoute.LOCAL));
            }
            else {
                String failure = future.cause() == null ? "unknown write failure" : future.cause().getMessage();
                result.complete(SendResult.failed(target, SendTargetType.CONNECTION, SendRoute.LOCAL, SendStatus.FAILED,
                        failure));
            }
        });
        delegate.channel().writeAndFlush(message, promise);
        return result;
    }

}
