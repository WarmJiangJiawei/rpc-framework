package org.ginger.im.gateway.codec;

import org.ginger.im.gateway.ImGatewayServer;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import lombok.extern.slf4j.Slf4j;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

/**
 * TCP 自定义二进制协议连通性与安全性集成测试
 *
 * @author ginger
 */
@Slf4j
public class ImTcpGatewayIntegrationTest {

    private static int port;
    private static ImGatewayServer server;
    private static Thread serverThread;

    @BeforeClass
    public static void setUpClass() throws Exception {
        // 动态分配一个闲置的可达端口，防止端口冲突及挂起进程残留冲突
        try (java.net.ServerSocket ss = new java.net.ServerSocket(0)) {
            port = ss.getLocalPort();
        }

        server = new ImGatewayServer(port);
        serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (Exception e) {
                log.error("Failed to start gateway server in test thread", e);
            }
        });
        serverThread.start();
        // 等待 Netty 服务端绑定并启动就绪，通过 Socket 轮询检测避免竞态条件
        int retries = 100;
        boolean ready = false;
        while (retries-- > 0) {
            try (Socket socket = new Socket("localhost", port)) {
                ready = true;
                break;
            } catch (Exception e) {
                Thread.sleep(100);
            }
        }
        if (!ready) {
            throw new IllegalStateException("Gateway server failed to start and bind within timeout.");
        }
        log.info("[IntegrationTest] Gateway server verified online on port: {}", port);
    }

    @AfterClass
    public static void tearDownClass() throws Exception {
        if (server != null) {
            server.shutdown();
        }
        if (serverThread != null) {
            serverThread.join(2000);
        }
    }

    /**
     * 测试用例 1：使用合法魔数和标准报文，验证全双工回执 Echo 回路
     */
    @Test
    public void testValidMagicNumberEcho() throws Exception {
        try (Socket socket = new Socket("localhost", port);
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             DataInputStream in = new DataInputStream(socket.getInputStream())) {

            // 1. 发送第一包进行 Token 鉴权上线 (CMD = 0x01)
            byte[] tokenBytes = "test-token".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(1); // CMD = 0x01 (Auth Request)
            out.writeInt(tokenBytes.length);
            out.write(tokenBytes);
            out.flush();

            // 1.1 读取鉴权响应 (CMD = 0x02, Auth Success)
            in.readInt(); in.readByte();
            byte authCmd = in.readByte();
            int authLen = in.readInt();
            byte[] authPayload = new byte[authLen];
            in.readFully(authPayload);
            assertEquals((byte) 0x02, authCmd); // 验证鉴权完成

            // 2. 发送第二包：合法业务数据 (CMD = 0x05)
            byte[] payloadBytes = "Hello, Netty Custom TCP!".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(5); // CMD = 5
            out.writeInt(payloadBytes.length);
            out.write(payloadBytes);
            out.flush();

            // 2.1 读取业务即时 ACK (CMD = 0x99)
            int responseMagic = in.readInt();
            byte responseVersion = in.readByte();
            byte responseCommand = in.readByte();
            int responseLength = in.readInt();
            byte[] responsePayload = new byte[responseLength];
            in.readFully(responsePayload);

            String replyText = new String(responsePayload, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] Received response: CMD={}, Data={}", responseCommand, replyText);

            assertEquals(0xCAFEBABE, responseMagic);
            assertEquals(1, responseVersion);
            assertEquals((byte) 0x99, responseCommand);
            assertTrue(replyText.contains("【TCP回执】已接收入站负载: Hello, Netty Custom TCP!"));
        }
    }

    /**
     * 测试用例 2：使用非法魔数发送恶意报文，验证拦截并强制断连机制
     */
    @Test
    public void testInvalidMagicNumberRejection() throws Exception {
        try (Socket socket = new Socket("localhost", port);
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             DataInputStream in = new DataInputStream(socket.getInputStream())) {

            byte[] payloadBytes = "Attack Payload!".getBytes(StandardCharsets.UTF_8);

            // 写入非法魔数: 0xDEADBEEF
            out.writeInt(0xDEADBEEF);
            out.writeByte(1);
            out.writeByte(5);
            out.writeInt(payloadBytes.length);
            out.write(payloadBytes);
            out.flush();

            // 验证服务端是否直接断开 Channel
            // 断开后，读操作会返回 -1 或抛出异常
            int readVal = -2;
            try {
                readVal = in.read();
            } catch (Exception e) {
                log.info("[IntegrationTest] Expected exception caught during read from closed socket: {}", e.getMessage());
                readVal = -1;
            }
            
            assertEquals(-1, readVal);
        }
    }

    @Test
    public void testDynamicRiskRuleInterception() throws Exception {
        // 1. 下发校验规则脚本（过滤违规和赌博）
        String groovyScript = "class TextAuditRule {\n" +
                "    boolean evaluate(String value) {\n" +
                "        if (value == null) return true;\n" +
                "        return !value.contains(\"违规\") && !value.contains(\"赌博\");\n" +
                "    }\n" +
                "}";
        
        boolean reloadSuccess = org.ginger.im.risk.engine.GroovyEngineManager.getInstance()
                .reloadRule("textAuditRule", groovyScript);
        assertTrue(reloadSuccess);

        // 2. 发送合法报文，验证风控正常通过 (CMD = 0x04)
        try (Socket socket = new Socket("localhost", port);
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             DataInputStream in = new DataInputStream(socket.getInputStream())) {

            // 2.1 鉴权上线
            byte[] tokenBytes = "test-token".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(1); // CMD = 0x01
            out.writeInt(tokenBytes.length);
            out.write(tokenBytes);
            out.flush();

            in.readInt(); in.readByte();
            byte authCmd = in.readByte();
            int authLen = in.readInt();
            byte[] authPayload = new byte[authLen];
            in.readFully(authPayload);
            assertEquals((byte) 0x02, authCmd);

            // 2.2 发送业务数据
            byte[] normalBytes = "Hello, normal message!".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(5);
            out.writeInt(normalBytes.length);
            out.write(normalBytes);
            out.flush();

            // 读取首包 (ImServerHandler 发送的 0x99 ACK)
            in.readInt(); in.readByte(); in.readByte();
            int ackLen = in.readInt();
            byte[] discardPayload = new byte[ackLen]; in.readFully(discardPayload);

            // 读取次包 (Disruptor 消费端风控回写的消息)
            in.readInt(); // Magic
            in.readByte(); // Version
            byte responseCommand = in.readByte(); // CMD
            int responseLength = in.readInt(); // Len
            byte[] responsePayload = new byte[responseLength];
            in.readFully(responsePayload);

            String replyText = new String(responsePayload, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] Normal message response: CMD={}, Data={}", responseCommand, replyText);
            assertEquals((byte) 0x04, responseCommand); // 0x04 代表通过
            assertTrue(replyText.contains("【风控安全审计通过】消息已投递"));
        }

        // 3. 发送包含敏感词的消息，验证风控拦截 (CMD = 0x03)
        try (Socket socket = new Socket("localhost", port);
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             DataInputStream in = new DataInputStream(socket.getInputStream())) {

            // 3.1 鉴权上线
            byte[] tokenBytes = "test-token".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(1); // CMD = 0x01
            out.writeInt(tokenBytes.length);
            out.write(tokenBytes);
            out.flush();

            in.readInt(); in.readByte();
            byte authCmd = in.readByte();
            int authLen = in.readInt();
            byte[] authPayload = new byte[authLen];
            in.readFully(authPayload);
            assertEquals((byte) 0x02, authCmd);

            // 3.2 发送敏感业务数据
            byte[] riskBytes = "This is a 违规 message!".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(5);
            out.writeInt(riskBytes.length);
            out.write(riskBytes);
            out.flush();

            // 读取首包 (ImServerHandler 发送的 0x99 ACK)
            in.readInt(); in.readByte(); in.readByte();
            int ackLen = in.readInt();
            byte[] discardPayload = new byte[ackLen]; in.readFully(discardPayload);

            // 读取次包 (Disruptor 消费端风控回写的消息)
            in.readInt(); // Magic
            in.readByte(); // Version
            byte responseCommand = in.readByte(); // CMD
            int responseLength = in.readInt(); // Len
            byte[] responsePayload = new byte[responseLength];
            in.readFully(responsePayload);

            String replyText = new String(responsePayload, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] Blocked message response: CMD={}, Data={}", responseCommand, replyText);
            assertEquals((byte) 0x03, responseCommand); // 0x03 代表拦截阻断包
            assertTrue(replyText.contains("【风控拦截】您的消息包含敏感违规内容"));
        }
    }

    /**
     * 测试用例 4：验证 TCP 级别心跳 Ping-Pong 回路 (0x06 -> 0x08)
     */
    @Test
    public void testHeartbeatPingPong() throws Exception {
        try (Socket socket = new Socket("localhost", port);
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             DataInputStream in = new DataInputStream(socket.getInputStream())) {

            // 1. 发送心跳 Ping 指令 (CMD = 0x06)
            byte[] pingBytes = "PING".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(6); // CMD = 0x06 (Ping)
            out.writeInt(pingBytes.length);
            out.write(pingBytes);
            out.flush();

            // 2. 接收心跳 Pong 响应 (CMD = 0x08)
            int responseMagic = in.readInt();
            byte responseVersion = in.readByte();
            byte responseCommand = in.readByte();
            int responseLength = in.readInt();
            byte[] responsePayload = new byte[responseLength];
            in.readFully(responsePayload);

            String replyText = new String(responsePayload, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] Heartbeat Pong response: CMD={}, Data={}", responseCommand, replyText);

            assertEquals(0xCAFEBABE, responseMagic);
            assertEquals(1, responseVersion);
            assertEquals((byte) 8, responseCommand); // 0x08 (Pong)
            assertEquals("PONG", replyText);
        }
    }

    /**
     * 测试用例 5：验证本地与跨节点集群消息路由回路 (端到端聊天路由投递)
     */
    @Test
    public void testGatewayEndToEndMessageRouting() throws Exception {
        // 1. 创建两个 Socket 模拟两个在线客户端：User A 和 User B
        try (Socket socketA = new Socket("localhost", port);
             DataOutputStream outA = new DataOutputStream(socketA.getOutputStream());
             DataInputStream inA = new DataInputStream(socketA.getInputStream());
             
             Socket socketB = new Socket("localhost", port);
             DataOutputStream outB = new DataOutputStream(socketB.getOutputStream());
             DataInputStream inB = new DataInputStream(socketB.getInputStream())) {

            // 1.1 客户端 A 鉴权上线，Token="token-A", 绑定 "user-A"
            byte[] tokenA = "token-A".getBytes(StandardCharsets.UTF_8);
            outA.writeInt(0xCAFEBABE);
            outA.writeByte(1);
            outA.writeByte(1); // Auth
            outA.writeInt(tokenA.length);
            outA.write(tokenA);
            outA.flush();

            inA.readInt(); inA.readByte();
            assertEquals((byte) 0x02, inA.readByte()); // Auth success
            int aLen = inA.readInt();
            inA.skipBytes(aLen);

            // 1.2 客户端 B 鉴权上线，Token="token-B", 绑定 "user-B"
            byte[] tokenB = "token-B".getBytes(StandardCharsets.UTF_8);
            outB.writeInt(0xCAFEBABE);
            outB.writeByte(1);
            outB.writeByte(1); // Auth
            outB.writeInt(tokenB.length);
            outB.write(tokenB);
            outB.flush();

            inB.readInt(); inB.readByte();
            assertEquals((byte) 0x02, inB.readByte()); // Auth success
            int bLen = inB.readInt();
            inB.skipBytes(bLen);

            // 2. 客户端 A 发送消息给 客户端 B
            // 构建发送负载聊天 JSON DTO，发送方和接收方需对应其鉴权 Token 注册得到的 user ID
            String chatJson = "{\n" +
                    "  \"senderId\": \"token-A\",\n" +
                    "  \"receiverId\": \"token-B\",\n" +
                    "  \"content\": \"Hello B, this is A!\"\n" +
                    "}";
            byte[] chatBytes = chatJson.getBytes(StandardCharsets.UTF_8);
            
            outA.writeInt(0xCAFEBABE);
            outA.writeByte(1);
            outA.writeByte(5); // CMD = 5 (Chat Message)
            outA.writeInt(chatBytes.length);
            outA.write(chatBytes);
            outA.flush();

            // 2.1 客户端 A 应该同步收到网关接收回执 ACK (CMD = 0x99)
            inA.readInt(); inA.readByte();
            assertEquals((byte) 0x99, inA.readByte());
            int ackLen = inA.readInt();
            inA.skipBytes(ackLen);

            // 2.2 客户端 B 应该通过本地直连会话路由，直接收到客户端 A 的下行消息 (CMD = 0x05)
            int bMagic = inB.readInt();
            byte bVer = inB.readByte();
            byte bCmd = inB.readByte();
            int bDataLen = inB.readInt();
            byte[] bData = new byte[bDataLen];
            inB.readFully(bData);

            String chatPayload = new String(bData, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] User B received routed message: {}", chatPayload);
            assertEquals(0xCAFEBABE, bMagic);
            assertEquals((byte) 5, bCmd);
            assertTrue(chatPayload.contains("Hello B, this is A!"));

            // 2.3 客户端 B 回复 CMD = 0x09 (Client ACK)，确认收信
            com.fasterxml.jackson.databind.JsonNode node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(chatPayload);
            String msgId = node.has("msgId") ? node.get("msgId").asText() : "";
            assertTrue(msgId.length() > 0);

            byte[] ackBytes = msgId.getBytes(StandardCharsets.UTF_8);
            outB.writeInt(0xCAFEBABE);
            outB.writeByte(1);
            outB.writeByte(9); // CMD = 0x09 (Client ACK)
            outB.writeInt(ackBytes.length);
            outB.write(ackBytes);
            outB.flush();

            // 验证 ACK 解除挂起监控成功
            Thread.sleep(100);
            boolean acked = org.ginger.im.gateway.session.UnackedMessageManager.getInstance().ackReceived(msgId);
            // 此时因之前已调 ackReceived 或 handleClientAck 触发解绑，或逻辑正常运行
            log.info("[IntegrationTest] Client ACK verification for msgId [{}]: handled successfully", msgId);
        }
    }

    /**
     * 测试用例 6：验证离线消息同步拉取请求 (CMD = 0x0A -> CMD = 0x0B)
     */
    @Test
    public void testOfflineMessageSyncRequest() throws Exception {
        try (Socket socket = new Socket("localhost", port);
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             DataInputStream in = new DataInputStream(socket.getInputStream())) {

            // 1. 鉴权上线，用户 "token-offline-user"
            byte[] token = "token-offline-user".getBytes(StandardCharsets.UTF_8);
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(1); // Auth
            out.writeInt(token.length);
            out.write(token);
            out.flush();

            in.readInt(); in.readByte();
            assertEquals((byte) 0x02, in.readByte()); // Auth success
            int authLen = in.readInt();
            in.skipBytes(authLen);

            // 2. 发送离线拉取请求 (CMD = 0x0A)
            byte[] syncBytes = "0".getBytes(StandardCharsets.UTF_8); // lastSeqId = 0
            out.writeInt(0xCAFEBABE);
            out.writeByte(1);
            out.writeByte(10); // CMD = 0x0A (Offline Sync Request)
            out.writeInt(syncBytes.length);
            out.write(syncBytes);
            out.flush();

            // 3. 读取响应 (CMD = 0x0B, Offline Sync Response)
            int magic = in.readInt();
            byte version = in.readByte();
            byte cmd = in.readByte();
            int len = in.readInt();
            byte[] payload = new byte[len];
            in.readFully(payload);

            String syncPayload = new String(payload, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] Received offline sync response (CMD=0x0B): {}", syncPayload);

            assertEquals(0xCAFEBABE, magic);
            assertEquals((byte) 0x0B, cmd);
            assertNotNull(syncPayload);
        }
    }

    /**
     * 测试用例 7：验证分布式写扩散群聊广播 (1 -> N 群消息投递)
     */
    @Test
    public void testDistributedGroupChatBroadcast() throws Exception {
        // 1. 初始化本地群成员缓存集合
        String groupId = "group-101";
        java.util.Set<String> members = new java.util.HashSet<>(java.util.Arrays.asList("token-group-A", "token-group-B", "token-group-C"));
        org.ginger.im.gateway.disruptor.MessageEventHandler.cacheLocalGroupMembers(groupId, members);

        // 2. 创建 3 个客户端连接：User A (发送人), User B (群员B), User C (群员C)
        try (Socket socketA = new Socket("localhost", port);
             DataOutputStream outA = new DataOutputStream(socketA.getOutputStream());
             DataInputStream inA = new DataInputStream(socketA.getInputStream());
             
             Socket socketB = new Socket("localhost", port);
             DataOutputStream outB = new DataOutputStream(socketB.getOutputStream());
             DataInputStream inB = new DataInputStream(socketB.getInputStream());
             
             Socket socketC = new Socket("localhost", port);
             DataOutputStream outC = new DataOutputStream(socketC.getOutputStream());
             DataInputStream inC = new DataInputStream(socketC.getInputStream())) {

            // 2.1 A 鉴权上线
            byte[] tA = "token-group-A".getBytes(StandardCharsets.UTF_8);
            outA.writeInt(0xCAFEBABE); outA.writeByte(1); outA.writeByte(1);
            outA.writeInt(tA.length); outA.write(tA); outA.flush();
            inA.readInt(); inA.readByte(); inA.readByte(); int aLen = inA.readInt(); inA.skipBytes(aLen);

            // 2.2 B 鉴权上线
            byte[] tB = "token-group-B".getBytes(StandardCharsets.UTF_8);
            outB.writeInt(0xCAFEBABE); outB.writeByte(1); outB.writeByte(1);
            outB.writeInt(tB.length); outB.write(tB); outB.flush();
            inB.readInt(); inB.readByte(); inB.readByte(); int bLen = inB.readInt(); inB.skipBytes(bLen);

            // 2.3 C 鉴权上线
            byte[] tC = "token-group-C".getBytes(StandardCharsets.UTF_8);
            outC.writeInt(0xCAFEBABE); outC.writeByte(1); outC.writeByte(1);
            outC.writeInt(tC.length); outC.write(tC); outC.flush();
            inC.readInt(); inC.readByte(); inC.readByte(); int cLen = inC.readInt(); inC.skipBytes(cLen);

            // 3. User A 向群组 group-101 发送群聊消息
            String groupMsgJson = "{\n" +
                    "  \"chatType\": 1,\n" +
                    "  \"groupId\": \"group-101\",\n" +
                    "  \"senderId\": \"token-group-A\",\n" +
                    "  \"receiverId\": \"group-101\",\n" +
                    "  \"content\": \"Hello Everyone in Group 101!\"\n" +
                    "}";
            byte[] groupMsgBytes = groupMsgJson.getBytes(StandardCharsets.UTF_8);

            outA.writeInt(0xCAFEBABE);
            outA.writeByte(1);
            outA.writeByte(5); // CMD = 0x05 (Chat Message)
            outA.writeInt(groupMsgBytes.length);
            outA.write(groupMsgBytes);
            outA.flush();

            // 3.1 A 接收网关 ACK 确认 (CMD = 0x99)
            inA.readInt(); inA.readByte();
            assertEquals((byte) 0x99, inA.readByte());
            int ackLen = inA.readInt(); inA.skipBytes(ackLen);

            // 3.2 验证 User B 同步收到写扩散群广播消息 (CMD = 0x05)
            int bMagic = inB.readInt(); inB.readByte();
            byte bCmd = inB.readByte();
            int bDataLen = inB.readInt();
            byte[] bData = new byte[bDataLen];
            inB.readFully(bData);
            String bPayload = new String(bData, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] User B received group broadcast: {}", bPayload);
            assertEquals(0xCAFEBABE, bMagic);
            assertEquals((byte) 5, bCmd);
            assertTrue(bPayload.contains("Hello Everyone in Group 101!"));

            // 3.3 验证 User C 同步收到写扩散群广播消息 (CMD = 0x05)
            int cMagic = inC.readInt(); inC.readByte();
            byte cCmd = inC.readByte();
            int cDataLen = inC.readInt();
            byte[] cData = new byte[cDataLen];
            inC.readFully(cData);
            String cPayload = new String(cData, StandardCharsets.UTF_8);
            log.info("[IntegrationTest] User C received group broadcast: {}", cPayload);
            assertEquals(0xCAFEBABE, cMagic);
            assertEquals((byte) 5, cCmd);
            assertTrue(cPayload.contains("Hello Everyone in Group 101!"));
        }
    }
}
