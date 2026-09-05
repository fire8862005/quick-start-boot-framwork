package org.dw.netty.api.context;

import java.util.concurrent.CompletionStage;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.SendResult;

/**
 * 业务消息处理上下文。
 * <p>
 * 业务扩展只通过该 interface 获取连接信息和回复消息，不依赖 Netty pipeline 实现细节。
 */
public interface MessageContext {

    String connectionId();

    String protocolName();

    CompletionStage<SendResult> reply(Message message);

}
