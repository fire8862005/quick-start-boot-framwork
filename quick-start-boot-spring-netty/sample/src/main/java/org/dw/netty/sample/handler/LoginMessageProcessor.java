package org.dw.netty.sample.handler;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.core.message.AbstractRequestProcessor;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.SampleLoginApplicationService;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 登录消息处理器。
 * <p>
 * 只负责从 Netty 连接上下文提取真实连接标识，
 * 并委派给 Sample 登录业务服务处理认证和会话登记。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginMessageProcessor extends AbstractRequestProcessor<LoginMessage, ResponseMessage> {

    private final SampleLoginApplicationService sampleLoginApplicationService;

    @Override
    protected ResponseMessage doProcessRequest(ChannelHandlerContext ctx, LoginMessage message) {
        String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
        return sampleLoginApplicationService.handleLogin(message, connectionId);
    }
}
