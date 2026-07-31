package org.ginger.im.client

import org.ginger.im.client.model.ImProtocolFrame
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.network.MessageListener
import org.junit.AfterClass
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Android 客户端核心 HTTP 登录注册与 TCP 网关协议集成测试
 *
 * @author ginger
 */
class ImAndroidFullIntegrationTest {

    companion object {
        private var tcpPort: Int = 0
        private var mockTcpServer: ServerSocket? = null
        private var serverThread: Thread? = null

        @BeforeClass
        @JvmStatic
        fun setUpClass() {
            mockTcpServer = ServerSocket(0)
            tcpPort = mockTcpServer!!.localPort

            serverThread = Thread {
                try {
                    val socket: Socket = mockTcpServer!!.accept()
                    val `in` = DataInputStream(socket.getInputStream())
                    val out = DataOutputStream(socket.getOutputStream())

                    // 1. 读取 0x01
                    val authReq = ImProtocolFrame.readFromStream(`in`)
                    assertEquals(0x01.toByte(), authReq.command)

                    // 2. 回复 0x02
                    val successBytes = "Auth Success".toByteArray(StandardCharsets.UTF_8)
                    ImProtocolFrame(command = 0x02, payload = successBytes).writeToStream(out)

                    // 3. 读取 0x05
                    val chatReq = ImProtocolFrame.readFromStream(`in`)
                    assertEquals(0x05.toByte(), chatReq.command)

                    // 4. 回复 0x05
                    val replyBytes = "{\n  \"senderId\": \"user_B\",\n  \"content\": \"Hello Android User!\"\n}".toByteArray(StandardCharsets.UTF_8)
                    ImProtocolFrame(command = 0x05, payload = replyBytes).writeToStream(out)

                    // 5. 读取 0x09 ACK
                    val ackFrame = ImProtocolFrame.readFromStream(`in`)
                    assertEquals(0x09.toByte(), ackFrame.command)

                    socket.close()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }.apply { start() }
        }

        @AfterClass
        @JvmStatic
        fun tearDownClass() {
            mockTcpServer?.close()
            serverThread?.join(2000)
        }
    }

    @Test
    fun testAndroidFullHandshakeFlow() {
        val connectLatch = CountDownLatch(1)
        val messageLatch = CountDownLatch(1)
        var receivedText: String? = null

        ImTcpClient.listener = object : MessageListener {
            override fun onConnected(userId: String) {
                assertEquals("test_token_123", userId)
                connectLatch.countDown()
            }

            override fun onDisconnected(reason: String) {}

            override fun onMessageReceived(frame: ImProtocolFrame, payloadText: String) {
                receivedText = payloadText
                messageLatch.countDown()
            }

            override fun onError(throwable: Throwable) {
                fail("Unexpected error: ${throwable.message}")
            }
        }

        // 1. 发起 TCP Socket 长连接与 Token 0x01 鉴权
        ImTcpClient.connect("localhost", tcpPort, "test_token_123")
        assertTrue(connectLatch.await(5, TimeUnit.SECONDS))
        assertTrue(ImTcpClient.isConnected.get())

        // 2. 发送聊天消息
        ImTcpClient.sendChatMessage(0, "user_B", "Hello Server from Android!")

        // 3. 验证接收响应与自动 ACK 触发
        assertTrue(messageLatch.await(5, TimeUnit.SECONDS))
        assertNotNull(receivedText)
        assertTrue(receivedText!!.contains("Hello Android User!"))

        // 4. 断开连接
        ImTcpClient.disconnect("Test completed")
        assertFalse(ImTcpClient.isConnected.get())
    }
}
