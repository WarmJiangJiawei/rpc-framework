//package org.ginger.im.client;
//
//import org.ginger.im.client.model.ImProtocolFrame;
//import org.ginger.im.client.network.ImTcpClient;
//import org.ginger.im.client.network.MessageListener;
//import org.junit.AfterClass;
//import org.junit.BeforeClass;
//import org.junit.Test;
//
//import java.io.DataInputStream;
//import java.io.DataOutputStream;
//import java.net.ServerSocket;
//import java.net.Socket;
//import java.nio.charset.StandardCharsets;
//import java.util.concurrent.CountDownLatch;
//import java.util.concurrent.TimeUnit;
//
//import static org.junit.Assert.*;
//
///**
// * Android 模块原生 TCP Client 单元与 Socket 握手测试
// *
// * @author ginger
// */
//public class ImTcpClientTest {
//
//    private static int port;
//    private static ServerSocket mockServer;
//    private static Thread serverThread;
//
//    @BeforeClass
//    public static void setUpClass() throws Exception {
//        mockServer = new ServerSocket(0);
//        port = mockServer.getLocalPort();
//
//        serverThread = new Thread(() -> {
//            try {
//                Socket socket = mockServer.accept();
//                DataInputStream in = new DataInputStream(socket.getInputStream());
//                DataOutputStream out = new DataOutputStream(socket.getOutputStream());
//
//                // 1. 读取 CMD = 0x01 Token 鉴权帧
//                ImProtocolFrame authReq = ImProtocolFrame.readFromStream(in);
//                assertEquals((byte) 0x01, authReq.getCommand());
//
//                // 2. 回复 CMD = 0x02 鉴权成功帧
//                byte[] successBytes = "Auth Success (Mock)".getBytes(StandardCharsets.UTF_8);
//                ImProtocolFrame authResp = new ImProtocolFrame((byte) 0x02, successBytes);
//                authResp.writeToStream(out);
//
//                // 3. 读取 CMD = 0x05 聊天消息帧
//                ImProtocolFrame chatReq = ImProtocolFrame.readFromStream(in);
//                assertEquals((byte) 0x05, chatReq.getCommand());
//
//                // 4. 回复 CMD = 0x05 下行消息帧
//                byte[] replyBytes = "{\n  \"msgId\": \"test-msg-123\",\n  \"content\": \"Hello Android Client!\"\n}".getBytes(StandardCharsets.UTF_8);
//                ImProtocolFrame chatResp = new ImProtocolFrame((byte) 0x05, replyBytes);
//                chatResp.writeToStream(out);
//
//                // 5. 读取客户端发出的 CMD = 0x09 Client ACK 确认帧
//                ImProtocolFrame ackFrame = ImProtocolFrame.readFromStream(in);
//                assertEquals((byte) 0x09, ackFrame.getCommand());
//
//                socket.close();
//            } catch (Exception e) {
//                e.printStackTrace();
//            }
//        });
//        serverThread.start();
//    }
//
//    @AfterClass
//    public static void tearDownClass() throws Exception {
//        if (mockServer != null && !mockServer.isClosed()) {
//            mockServer.close();
//        }
//        if (serverThread != null) {
//            serverThread.join(2000);
//        }
//    }
//
//    @Test
//    public void testAndroidSocketClientHandshakeAndAck() throws Exception {
//        CountDownLatch connectLatch = new CountDownLatch(1);
//        CountDownLatch messageLatch = new CountDownLatch(1);
//        final String[] receivedMessage = new String[1];
//
//        ImTcpClient client = ImTcpClient.getInstance();
//        client.setMessageListener(new MessageListener() {
//            @Override
//            public void onConnected(String userId) {
//                assertEquals("token-android-user", userId);
//                connectLatch.countDown();
//            }
//
//            @Override
//            public void onDisconnected(String reason) {}
//
//            @Override
//            public void onMessageReceived(ImProtocolFrame frame, String payloadText) {
//                receivedMessage[0] = payloadText;
//                messageLatch.countDown();
//            }
//
//            @Override
//            public void onError(Throwable throwable) {
//                fail("Unexpected error: " + throwable.getMessage());
//            }
//        });
//
//        // 1. 发起 Socket 连接与 0x01 鉴权
//        client.connect("localhost", port, "token-android-user");
//        assertTrue(connectLatch.await(5, TimeUnit.SECONDS));
//        assertTrue(client.isConnected());
//
//        // 2. 发送 0x05 消息
//        client.sendChatMessage(0, "user-B", "Hello Server!");
//
//        // 3. 验证收到服务器回复 0x05
//        assertTrue(messageLatch.await(5, TimeUnit.SECONDS));
//        assertNotNull(receivedMessage[0]);
//        assertTrue(receivedMessage[0].contains("Hello Android Client!"));
//
//        // 4. 断开连接
//        client.disconnect("Test finished");
//        assertFalse(client.isConnected());
//    }
//}
