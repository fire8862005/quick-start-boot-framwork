package org.dw.netty.sample.client;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Scanner;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.LoginMessage;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * 简单的Netty客户端示例
 * <p>
 * 使用Java标准Socket API实现的简单客户端，用于演示如何发送登录消息
 * 这个实现比完整的Netty客户端更简单，更容易理解
 * 
 * @author praying
 * @date 2024/7/1
 */
public class SimpleNettyClient {
    
    private final String host;
    private final int port;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private final ObjectMapper objectMapper;
    private String username;
    private boolean connected = false;
    
    public SimpleNettyClient(String host, int port) {
        this.host = host;
        this.port = port;
        this.objectMapper = new ObjectMapper();
    }
    
    /**
     * 连接到服务器
     */
    public void connect() throws Exception {
        try {
            socket = new Socket(host, port);
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            connected = true;
            System.out.println("已连接到服务器:" + host + ":" + port);
            
            // 启动接收消息的线程
            startReceiveThread();
        } catch (Exception e) {
            System.err.println("连接服务器失败: {}" + e.getMessage());
            disconnect();
            throw e;
        }
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        connected = false;
        try {
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null) socket.close();
        } catch (Exception e) {
            System.err.println("断开连接时发生错误: {}"+ e.getMessage());
        }
        System.out.println("已断开连接");
    }
    
    /**
     * 启动接收消息的线程
     */
    private void startReceiveThread() {
        Thread receiveThread = new Thread(() -> {
            try {
                String message;
                while (connected && (message = in.readLine()) != null) {
                    System.out.println("收到消息: {}"+ message);
                }
            } catch (Exception e) {
                System.err.println("接收消息时发生错误: {}" + e.getMessage());
            }
        });
        receiveThread.setDaemon(true);
        receiveThread.start();
    }
    
    /**
     * 发送登录消息
     */
    public void login(String username, String password) throws Exception {
        if (!connected) {
            System.err.println("未连接到服务器，无法发送登录消息");
            return;
        }
        
        this.username = username;
        
        // 创建登录消息
        LoginMessage loginMessage = new LoginMessage(username, password);
        loginMessage.setClientType("java-simple");
        loginMessage.setClientVersion("1.0.0");
        loginMessage.setDeviceId("simple-device-" + UUID.randomUUID().toString().substring(0, 8));

        // 序列化并发送
        byte[] messageBytes = objectMapper.writeValueAsBytes(loginMessage);
        int length = messageBytes.length;

        // 创建包含长度前缀和消息内容的ByteBuf
        ByteBuf buf = Unpooled.buffer();
        buf.writeInt(length);  // 写入4字节长度
        buf.writeBytes(messageBytes);  // 写入消息内容
        
        // 将ByteBuf转换为字节数组并发送
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        socket.getOutputStream().write(bytes);
        socket.getOutputStream().flush();

        System.out.println("已发送登录消息: "+ loginMessage);
    }
    
    /**
     * 发送聊天消息
     */
    public void sendChatMessage(String content, String targetUser) throws Exception {
        if (!connected) {
            System.err.println("未连接到服务器，无法发送聊天消息");
            return;
        }
        
        if (username == null) {
            System.err.println("未登录，无法发送聊天消息");
            return;
        }
        
        // 创建聊天消息
        ChatMessage chatMessage = new ChatMessage(username, content);
        
        if (targetUser != null && !targetUser.isEmpty()) {
            chatMessage.setTargetUser(targetUser);
            chatMessage.setChatType("private");
        }
        
        // 序列化并发送
        byte[] messageBytes = objectMapper.writeValueAsBytes(chatMessage);
        int length = messageBytes.length;

        // 创建包含长度前缀和消息内容的ByteBuf
        ByteBuf buf = Unpooled.buffer();
        buf.writeInt(length);  // 写入4字节长度
        buf.writeBytes(messageBytes);  // 写入消息内容
        
        // 将ByteBuf转换为字节数组并发送
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        socket.getOutputStream().write(bytes);
        socket.getOutputStream().flush();

        System.out.println("已发送聊天消息: " + chatMessage);
    }
    
    /**
     * 交互式命令行
     */
    public void startInteractive() {
        Scanner scanner = new Scanner(System.in);
        
        try {
            while (connected) {
                System.out.println("\n可用命令:");
                System.out.println("1. login <username> <password> - 用户登录");
                System.out.println("2. chat <content> - 发送群聊消息");
                System.out.println("3. private <target_user> <content> - 发送私聊消息");
                System.out.println("4. quit - 退出");
                
                System.out.print("\n请输入命令: ");
                String command = scanner.nextLine().trim();
                
                if (command.equals("quit")) {
                    break;
                } else if (command.startsWith("login ")) {
                    String[] parts = command.split(" ", 3);
                    if (parts.length >= 3) {
                        login(parts[1], parts[2]);
                    } else {
                        System.out.println("用法: login <username> <password>");
                    }
                } else if (command.startsWith("chat ")) {
                    String content = command.substring(5);
                    if (!content.isEmpty()) {
                        sendChatMessage(content, null);
                    } else {
                        System.out.println("用法: chat <content>");
                    }
                } else if (command.startsWith("private ")) {
                    String[] parts = command.split(" ", 3);
                    if (parts.length >= 3) {
                        sendChatMessage(parts[2], parts[1]);
                    } else {
                        System.out.println("用法: private <target_user> <content>");
                    }
                } else {
                    System.out.println("未知命令");
                }
            }
        } catch (Exception e) {
            System.err.println("发生错误: " + e.getMessage());
        } finally {
            scanner.close();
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
        
        SimpleNettyClient client = new SimpleNettyClient(host, port);
        
        try {
            // 连接到服务器
            client.connect();
            
            // 启动交互式命令行
            client.startInteractive();
            
        } catch (Exception e) {
            System.err.println("客户端运行异常" +e.getMessage());
        } finally {
            // 断开连接
            client.disconnect();
        }
    }
} 