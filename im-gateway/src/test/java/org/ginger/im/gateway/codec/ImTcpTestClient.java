package org.ginger.im.gateway.codec;

import lombok.extern.slf4j.Slf4j;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * 独立的 TCP 自定义二进制协议测试客户端
 * 用于手动启动网关服务 (ImGatewayServer) 后，单独运行此客户端以测试连通性
 *
 * @author ginger
 */
@Slf4j
public class ImTcpTestClient {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 8080; // 默认对接网关服务端监听的 8080 端口

    public static void main(String[] args) {
        log.info("Starting TCP test client, connecting to {}:{}", HOST, PORT);
        
        try (Socket socket = new Socket(HOST, PORT);
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             DataInputStream in = new DataInputStream(socket.getInputStream())) {
            
            log.info("Connection established successfully!");

            // 1. 组装发送字节数据
            byte[] payloadBytes = "Hello, Netty Custom TCP! This is a manual test.".getBytes(StandardCharsets.UTF_8);
            
            // 写入自定义协议包: Magic Number (4B) -> Version (1B) -> Command (1B) -> Length (4B) -> Payload (NB)
            out.writeInt(0xCAFEBABE);
            out.writeByte(1); // Version
            out.writeByte(5); // Command
            out.writeInt(payloadBytes.length); // Payload length
            out.write(payloadBytes); // Payload
            out.flush();
            log.info("Sent packet: Magic=0xCAFEBABE, Command=5, Payload='{}'", new String(payloadBytes, StandardCharsets.UTF_8));

            // 2. 同步读取服务端响应并解码
            int responseMagic = in.readInt();
            byte responseVersion = in.readByte();
            byte responseCommand = in.readByte();
            int responseLength = in.readInt();
            byte[] responsePayload = new byte[responseLength];
            in.readFully(responsePayload);

            String replyText = new String(responsePayload, StandardCharsets.UTF_8);
            log.info("Received reply from server:");
            log.info(" - Magic: 0x{}", Integer.toHexString(responseMagic).toUpperCase());
            log.info(" - Version: {}", responseVersion);
            log.info(" - Command: 0x{} ({})", Integer.toHexString(responseCommand & 0xFF).toUpperCase(), responseCommand);
            log.info(" - Length: {}", responseLength);
            log.info(" - Content: {}", replyText);

        } catch (Exception e) {
            log.error("TCP Client communication error", e);
        }
    }
}
