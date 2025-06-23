package org.dw.netty.sample.client;

import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.LoginMessage;
import org.dw.netty.sample.message.ResponseMessage;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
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
import io.netty.handler.codec.json.JsonObjectDecoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.CharsetUtil;

/**
 * Netty客户端示例
 * <p>
 * 演示如何使用Java和Netty框架连接到服务器并发送登录消息
 * 
 * @author praying
 * @date 2024/7/1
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
        this.objectMapper = new ObjectMapper();
    }
    
    /**
     * 连接到服务器
     */
    public void connect() throws Exception {
        group = new NioEventLoopGroup();
        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioSocketChannel.class)
                    .remoteAddress(new InetSocketAddress(host, port))
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ChannelPipeline pipeline = ch.pipeline();
                            // 添加心跳处理器
                            pipeline.addLast(new IdleStateHandler(0, 30, 0, TimeUnit.SECONDS));
                            // 添加JSON解码器
                            pipeline.addLast(new JsonObjectDecoder());
                            // 添加字符串编解码器
                            pipeline.addLast(new StringDecoder(CharsetUtil.UTF_8));
                            pipeline.addLast(new StringEncoder(CharsetUtil.UTF_8));
                            // 添加消息处理器
                            pipeline.addLast(new ClientHandler());
                        }
                    });
            
            // 连接到服务器
            ChannelFuture future = bootstrap.connect().sync();
            channel = future.channel();
            System.out.println("已连接到服务器: " + host + ":" + port);
        } catch (Exception e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            disconnect();
            throw e;
        }
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        if (channel != null) {
            channel.close();
            channel = null;
        }
        if (group != null) {
            group.shutdownGracefully();
        }
        System.out.println("已断开连接");
    }
    
    /**
     * 发送登录消息
     */
    public void login(String username, String password) throws Exception {
        if (channel == null || !channel.isActive()) {
            System.err.println("未连接到服务器，无法发送登录消息");
            return;
        }
        
        this.username = username;
        
        // 创建登录消息
        LoginMessage loginMessage = new LoginMessage(username, password);
        loginMessage.setClientType("java");
        loginMessage.setClientVersion("1.0.0");
        loginMessage.setDeviceId("device-java-" + UUID.randomUUID().toString().substring(0, 8));
        
        // 序列化并发送
        String jsonMessage = objectMapper.writeValueAsString(loginMessage);
        ByteBuf buffer = Unpooled.copiedBuffer(jsonMessage, CharsetUtil.UTF_8);
        channel.writeAndFlush(buffer);
        
        System.out.println("已发送登录消息: " + jsonMessage);
    }
    
    /**
     * 发送聊天消息
     */
    public void sendChatMessage(String content, String targetUser) throws Exception {
        if (channel == null || !channel.isActive()) {
            System.err.println("未连接到服务器，无法发送聊天消息");
            return;
        }
        
        if (username == null) {
            System.err.println("请先登录");
            return;
        }
        
        // 创建聊天消息
        ChatMessage chatMessage = new ChatMessage(username, content);
        
        if (targetUser != null && !targetUser.isEmpty()) {
            chatMessage.setTargetUser(targetUser);
            chatMessage.setChatType("private");
        }
        
        // 序列化并发送
        String jsonMessage = objectMapper.writeValueAsString(chatMessage);
        ByteBuf buffer = Unpooled.copiedBuffer(jsonMessage, CharsetUtil.UTF_8);
        channel.writeAndFlush(buffer);
        
        System.out.println("已发送聊天消息: " + jsonMessage);
    }
    
    /**
     * 客户端消息处理器
     */
    private class ClientHandler extends SimpleChannelInboundHandler<String> {
        
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, String msg) throws Exception {
            System.out.println("收到消息: " + msg);
            
            // 尝试解析为响应消息
            try {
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
    
    /**
     * 主方法，用于测试客户端
     */
    public static void main(String[] args) {
        // 默认连接参数
        String host = "localhost";
        int port = 9090;
        
        // 从命令行参数获取连接信息
        if (args.length >= 2) {
            host = args[0];
            port = Integer.parseInt(args[1]);
        }
        
        NettyClient client = new NettyClient(host, port);
        
        try {
            // 连接到服务器
            client.connect();
            
            // 登录
            client.login("user1", "password123");
            
            // 等待一段时间，确保消息处理完成
            Thread.sleep(2000);
            
            // 发送聊天消息
            client.sendChatMessage("你好，这是一条测试消息", null);
            
            // 发送私聊消息
            client.sendChatMessage("你好，这是一条私聊测试消息", "user2");
            
            // 等待一段时间，确保消息处理完成
            Thread.sleep(5000);
            
        } catch (Exception e) {
            System.err.println("客户端运行异常: " + e.getMessage());
            e.printStackTrace();
        } finally {
            // 断开连接
            client.disconnect();
        }
    }
} 