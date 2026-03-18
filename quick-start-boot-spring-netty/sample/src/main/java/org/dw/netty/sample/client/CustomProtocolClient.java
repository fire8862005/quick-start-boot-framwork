package org.dw.netty.sample.client;

import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Sample 自定义协议客户端。
 * <p>
 * 默认发送 `example|5|hello custom protocol` 到 `sample-custom` 协议服务端。
 */
public class CustomProtocolClient {

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 9191;
        String payload = args.length > 2 ? args[2] : "example|5|hello custom protocol";

        try (Socket socket = new Socket(host, port);
             OutputStream outputStream = socket.getOutputStream()) {
            // custom 协议示例故意保持成“直接写文本 + 换行”，
            // 这样最容易看清协议定义、mapper 和 processor 的接入边界。
            outputStream.write((payload + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
            outputStream.flush();
            System.out.println("已发送 custom 协议消息: " + payload);
        }
    }
}
