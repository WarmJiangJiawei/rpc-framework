package org.ginger.im.client

import org.ginger.im.client.model.ImProtocolFrame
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
 * Kotlin 单元与 Socket 握手响应集成测试
 *
 * @author ginger
 */
class ImKotlinTcpClientTest {

    companion object {
        private var port: Int = 0
        private var mockServer: ServerSocket? = null
        private var serverThread: Thread? = null

        @BeforeClass
        @JvmStatic
        fun setUpClass() {
            mockServer = ServerSocket(0)
            port = mockServer!!.localPort

            serverThread = Thread {
                try {
                    val socket: Socket = mockServer!!.accept()
                    val `in` = DataInputStream(socket.getInputStream())
                    val out = DataOutputStream(socket.getOutputStream())

                    // 1. 读取 0x01
                    val authReq = ImProtocolFrame.readFromStream(`in`)
                    assertEquals(0x01.toByte(), authReq.command)

                    // 2. 回复 0x02
                    val successBytes = "Auth Success (Kotlin)".toByteArray(StandardCharsets.UTF_8)
                    ImProtocolFrame(command = 0x02, payload = successBytes).writeToStream(out)

                    // 3. 读取 0x05
                    val chatReq = ImProtocolFrame.readFromStream(`in`)
                    assertEquals(0x05.toByte(), chatReq.command)

                    // 4. 回复 0x05
                    val replyBytes = "{\n  \"msgId\": \"kt-msg-123\",\n  \"content\": \"Hello Kotlin Client!\"\n}".toByteArray(StandardCharsets.UTF_8)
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
            mockServer?.close()
            serverThread?.join(2000)
        }
    }

    @Test
    fun testKotlinSocketClientHandshakeAndAck() {
        val connectLatch = CountDownLatch(1)
        val messageLatch = CountDownLatch(1)
        var receivedMessage: String? = null

        ImTcpClient.listener = object : MessageListener {
            override fun onConnected(userId: String) {
                assertEquals("token-kotlin-user", userId)
                connectLatch.countDown()
            }

            override fun onDisconnected(reason: String) {}

            override fun onMessageReceived(frame: ImProtocolFrame, payloadText: String) {
                receivedMessage = payloadText
                messageLatch.countDown()
            }

            override fun onError(throwable: Throwable) {
                fail("Unexpected error: ${throwable.message}")
            }
        }

        // 1. 发起 Socket 连接
        ImTcpClient.connect("localhost", port, "token-kotlin-user")
        assertTrue(connectLatch.await(5, TimeUnit.SECONDS))
        assertTrue(ImTcpClient.isConnected.get())

        // 2. 发送聊天消息
        ImTcpClient.sendChatMessage(0, "user-B", "Hello from Kotlin!")

        // 3. 等待下行消息与 ACK
        assertTrue(messageLatch.await(5, TimeUnit.SECONDS))
        assertNotNull(receivedMessage)
        assertTrue(receivedMessage!!.contains("Hello Kotlin Client!"))

        // 4. 断开连接
        ImTcpClient.disconnect("Test complete")
        assertFalse(ImTcpClient.isConnected.get())
    }
}
