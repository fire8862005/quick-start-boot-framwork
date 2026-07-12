package org.dw.netty.sample.client;

import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.api.json.NettyJsonObjectMapperFactory;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.CharsetUtil;

/**
 * Netty 客户端示例。
 * <p>
 * 默认按 `json` 协议收发消息。
 */
public class NettyClient {

    private final String host;
    private final int port;
    private Channel channel;
    private EventLoopGroup group;
    private final ObjectMapper objectMapper;
    private String username;

    public NettyClient(String host, int port) {
        this.host = host;
        this.port = port;
        this.objectMapper = NettyJsonObjectMapperFactory.createDefaultMapper();
    }

    public void connect() throws Exception {
        group = new NioEventLoopGroup();
        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioSocketChannel.class)
                    .remoteAddress(new InetSocketAddress(host, port))
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ChannelPipeline pipeline = ch.pipeline();
                            // 客户端 pipeline 必须和服务端 JSON 协议保持一致：
                            // 4 字节长度头 + UTF-8 字符串 + JSON 消息体。
                            pipeline.addLast(new IdleStateHandler(0, 30, 0, TimeUnit.SECONDS));
                            pipeline.addLast(new LengthFieldBasedFrameDecoder(1024 * 1024, 0, 4, 0, 4));
                            pipeline.addLast(new StringDecoder(CharsetUtil.UTF_8));
                            pipeline.addLast(new LengthFieldPrepender(4));
                            pipeline.addLast(new StringEncoder(CharsetUtil.UTF_8));
                            pipeline.addLast(new ClientHandler());
                        }
                    });

            ChannelFuture future = bootstrap.connect().sync();
            channel = future.channel();
            System.out.println("已连接到服务器: " + host + ":" + port);
        } catch (Exception e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            disconnect();
            throw e;
        }
    }

    public void disconnect() {
        if (channel != null) {
            channel.close();
            channel = null;
        }
        if (group != null) {
            group.shutdownGracefully();
            group = null;
        }
        System.out.println("已断开连接");
    }

    public void login(String username, String password) throws Exception {
        if (channel == null || !channel.isActive()) {
            System.err.println("未连接到服务器，无法发送登录消息");
            return;
        }

        this.username = username;
        // 这里构造的是 sample 默认 JSON 协议中的登录消息，不直接手写 JSON 文本，
        // 目的是演示业务方正常应围绕 Message 模型发消息。
        LoginMessage loginMessage = new LoginMessage(username, password);
        loginMessage.setClientType("java");
        loginMessage.setClientVersion("1.0.0");
        loginMessage.setDeviceId("device-java-" + UUID.randomUUID().toString().substring(0, 8));

        String jsonMessage = objectMapper.writeValueAsString(loginMessage);
        channel.writeAndFlush(jsonMessage);
        System.out.println("已发送登录消息: " + jsonMessage);
    }

    public void sendChatMessage(String content, String targetUser) throws Exception {
        if (channel == null || !channel.isActive()) {
            System.err.println("未连接到服务器，无法发送聊天消息");
            return;
        }
        if (username == null) {
            System.err.println("请先登录");
            return;
        }

        ChatMessage chatMessage = new ChatMessage(username, content);
        if (targetUser != null && !targetUser.isEmpty()) {
            // 给 targetUser 赋值后，Sample 业务层会把它视为私聊消息。
            chatMessage.setTargetUser(targetUser);
            chatMessage.setChatType("private");
        }

        String jsonMessage = objectMapper.writeValueAsString(chatMessage);
        channel.writeAndFlush(jsonMessage);
        System.out.println("已发送聊天消息: " + jsonMessage);
    }

    private class ClientHandler extends SimpleChannelInboundHandler<String> {

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, String msg) throws Exception {
            System.out.println("收到消息: " + msg);
            try {
                // 默认优先按 Sample 的统一响应模型解析，解析失败再退回“普通文本消息”打印。
                ResponseMessage response = objectMapper.readValue(msg, ResponseMessage.class);
                if (response.isSuccess()) {
                    System.out.println("请求成功: " + response.getData());
                } else {
                    System.err.println("请求失败: " + response.getCode() + " - " + response.getMessage());
                }
            } catch (Exception e) {
                System.out.println("收到其他类型消息: " + msg);
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            System.err.println("发生异常: " + cause.getMessage());
            ctx.close();
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            System.out.println("连接已建立");
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            System.out.println("连接已断开");
        }
    }

    public static void main(String[] args) {
        String host = "localhost";
        int port = 9090;

        if (args.length >= 2) {
            host = args[0];
            port = Integer.parseInt(args[1]);
        }

        // main 里保留最小演示流程，目的是让第一次运行时不用额外写客户端脚本也能看到完整链路。
        NettyClient client = new NettyClient(host, port);

        try {
            client.connect();
            client.login("dw", "123");
            Thread.sleep(2000);
            client.sendChatMessage("你好，这是一条测试消息", null);
            client.sendChatMessage("你好，这是一条私聊测试消息", "dw1");
            Thread.sleep(5000);
        } catch (Exception e) {
            System.err.println("客户端运行异常: " + e.getMessage());
            e.printStackTrace();
        } finally {
            client.disconnect();
        }
    }
}
