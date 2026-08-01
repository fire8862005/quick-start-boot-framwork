package org.dw.netty.sample.client;

import java.io.EOFException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.Scanner;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.api.json.NettyJsonObjectMapperFactory;
import org.dw.netty.sample.client.support.JsonFrameSupport;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.message.LoginMessage;

/**
 * 简单 Socket 客户端示例。
 * <p>
 * 使用 Java 标准 Socket API 按 `json` 协议收发消息。
 */
public class SimpleNettyClient {

    private final String host;

    private final int port;

    private Socket socket;

    private InputStream inputStream;

    private OutputStream outputStream;

    private final ObjectMapper objectMapper;

    private String username;

    private boolean connected = false;

    public SimpleNettyClient(String host, int port) {
        this.host = host;
        this.port = port;
        this.objectMapper = NettyJsonObjectMapperFactory.createDefaultMapper();
    }

    public void connect() throws Exception {
        try {
            socket = new Socket(host, port);
            inputStream = socket.getInputStream();
            outputStream = socket.getOutputStream();
            connected = true;
            System.out.println("已连接到服务器: " + host + ":" + port);
            // 接收线程单独后台运行，便于主线程继续交互式输入命令。
            startReceiveThread();
        }
        catch (Exception e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            disconnect();
            throw e;
        }
    }

    public void disconnect() {
        connected = false;
        try {
            if (inputStream != null) {
                inputStream.close();
                inputStream = null;
            }
            if (outputStream != null) {
                outputStream.close();
                outputStream = null;
            }
            if (socket != null) {
                socket.close();
                socket = null;
            }
        }
        catch (Exception e) {
            System.err.println("断开连接时发生错误: " + e.getMessage());
        }
        System.out.println("已断开连接");
    }

    private void startReceiveThread() {
        Thread receiveThread = new Thread(() -> {
            try {
                while (connected && inputStream != null) {
                    // 这里直接复用 JsonFrameSupport，和服务端 JSON 协议保持同一套帧规则。
                    String message = JsonFrameSupport.readFrameAsString(inputStream);
                    System.out.println("收到消息: " + message);
                }
            }
            catch (EOFException ignored) {
                if (connected) {
                    System.err.println("服务器已关闭连接");
                }
            }
            catch (Exception e) {
                if (connected) {
                    System.err.println("接收消息时发生错误: " + e.getMessage());
                }
            }
        }, "simple-netty-client-receiver");
        receiveThread.setDaemon(true);
        receiveThread.start();
    }

    public void login(String username, String password) throws Exception {
        if (!connected || outputStream == null) {
            System.err.println("未连接到服务器，无法发送登录消息");
            return;
        }

        this.username = username;
        // 简单客户端同样走统一 Message 模型，只是底层改成最朴素的 Socket I/O。
        LoginMessage loginMessage = new LoginMessage(username, password);
        loginMessage.setClientType("java-simple");
        loginMessage.setClientVersion("1.0.0");
        loginMessage.setDeviceId("simple-device-" + UUID.randomUUID().toString().substring(0, 8));

        JsonFrameSupport.writeFrame(outputStream, objectMapper.writeValueAsBytes(loginMessage));
        System.out.println("已发送登录消息: " + loginMessage);
    }

    public void sendChatMessage(String content, String targetUser) throws Exception {
        if (!connected || outputStream == null) {
            System.err.println("未连接到服务器，无法发送聊天消息");
            return;
        }
        if (username == null) {
            System.err.println("未登录，无法发送聊天消息");
            return;
        }

        ChatMessage chatMessage = new ChatMessage(username, content);
        if (targetUser != null && !targetUser.isEmpty()) {
            chatMessage.setTargetUser(targetUser);
            chatMessage.setChatType("private");
        }

        JsonFrameSupport.writeFrame(outputStream, objectMapper.writeValueAsBytes(chatMessage));
        System.out.println("已发送聊天消息: " + chatMessage);
    }

    public void startInteractive() {
        Scanner scanner = new Scanner(System.in);
        try {
            while (connected) {
                // 交互命令保持和 Sample 业务语义一一对应，方便边看代码边手工验证。
                System.out.println("\n可用命令:");
                System.out.println("1. login <username> <password> - 用户登录");
                System.out.println("2. chat <content> - 发送群聊消息");
                System.out.println("3. private <target_user> <content> - 发送私聊消息");
                System.out.println("4. quit - 退出");

                System.out.print("\n请输入命令: ");
                String command = scanner.nextLine().trim();

                if (command.equals("quit")) {
                    break;
                }
                if (command.startsWith("login ")) {
                    String[] parts = command.split(" ", 3);
                    if (parts.length >= 3) {
                        login(parts[1], parts[2]);
                    }
                    else {
                        System.out.println("用法: login <username> <password>");
                    }
                    continue;
                }
                if (command.startsWith("chat ")) {
                    String content = command.substring(5);
                    if (!content.isEmpty()) {
                        sendChatMessage(content, null);
                    }
                    else {
                        System.out.println("用法: chat <content>");
                    }
                    continue;
                }
                if (command.startsWith("private ")) {
                    String[] parts = command.split(" ", 3);
                    if (parts.length >= 3) {
                        sendChatMessage(parts[2], parts[1]);
                    }
                    else {
                        System.out.println("用法: private <target_user> <content>");
                    }
                    continue;
                }
                System.out.println("未知命令");
            }
        }
        catch (Exception e) {
            System.err.println("发生错误: " + e.getMessage());
        }
        finally {
            scanner.close();
        }
    }

    public static void main(String[] args) {
        String host = "localhost";
        int port = 9090;

        if (args.length >= 2) {
            host = args[0];
            port = Integer.parseInt(args[1]);
        }

        SimpleNettyClient client = new SimpleNettyClient(host, port);
        try {
            client.connect();
            client.startInteractive();
        }
        catch (Exception e) {
            System.err.println("客户端运行异常: " + e.getMessage());
        }
        finally {
            client.disconnect();
        }
    }

}
