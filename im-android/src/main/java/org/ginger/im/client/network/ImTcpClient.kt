package org.ginger.im.client.network

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.ginger.im.client.model.ImProtocolFrame
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Kotlin 原生单例 Socket 长连接网络引擎
 * 具备鉴权握手 (0x01/0x02)、定时心跳 (0x06/0x08)、自动 ACK (0x09) 与容灾重连能力
 *
 * @author ginger
 */
object ImTcpClient {

    private val mapper = jacksonObjectMapper()

    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null

    var host: String = "localhost"
    var port: Int = 52025
    var token: String = ""
    var userId: String = ""

    val isConnected = AtomicBoolean(false)
    val isConnecting = AtomicBoolean(false)

    var listener: MessageListener? = null
    var messageCallback: ((String, String, String) -> Unit)? = null
    var connectionCallback: ((Boolean, String) -> Unit)? = null

    fun setMessageListener(callback: (String, String, String) -> Unit) {
        this.messageCallback = callback
    }

    fun setConnectionListener(callback: (Boolean, String) -> Unit) {
        this.connectionCallback = callback
    }

    private var readThread: Thread? = null
    private val timerScheduler: ScheduledExecutorService = Executors.newScheduledThreadPool(2)
    private var heartbeatFuture: ScheduledFuture<*>? = null

    /**
     * 发起 TCP 连接并进行 Token 鉴权 (CMD = 0x01)
     */
    fun connect(host: String, port: Int, token: String, userId: String = "") {
        this.host = host
        this.port = port
        this.token = token
        if (userId.isNotEmpty()) {
            this.userId = userId
        }

        if (isConnecting.get() || isConnected.get()) return

        isConnecting.set(true)
        Executors.newSingleThreadExecutor().submit { doConnect() }
    }

    private fun doConnect() {
        try {
            socket = Socket(host, port)
            input = DataInputStream(socket!!.getInputStream())
            output = DataOutputStream(socket!!.getOutputStream())

            // 1. 发送 CMD = 0x01 Token 鉴权请求
            val tokenBytes = token.toByteArray(StandardCharsets.UTF_8)
            val authFrame = ImProtocolFrame(command = 0x01, payload = tokenBytes)
            authFrame.writeToStream(output!!)

            // 2. 接收 CMD = 0x02 鉴权成功响应
            val respFrame = ImProtocolFrame.readFromStream(input!!)
            if (respFrame.command == 0x02.toByte()) {
                if (this.userId.isEmpty()) {
                    this.userId = token
                }
                isConnected.set(true)
                isConnecting.set(false)

                listener?.onConnected(userId)
                connectionCallback?.invoke(true, "● 已连接")

                startReadLoop()
                startHeartbeatTimer()
            } else {
                throw IOException("Authentication rejected by gateway. Command: ${respFrame.command}")
            }
        } catch (e: Exception) {
            isConnecting.set(false)
            isConnected.set(false)
            closeSocket()
            listener?.onError(e)
            connectionCallback?.invoke(false, "● 未连接")
        }
    }

    private fun startReadLoop() {
        readThread = Thread({
            while (isConnected.get() && socket?.isClosed == false) {
                try {
                    val frame = ImProtocolFrame.readFromStream(input!!)
                    val payloadText = String(frame.payload, StandardCharsets.UTF_8)

                    // 拦截 CMD = 0x08 Pong
                    if (frame.command == 0x08.toByte()) continue

                    // 收到 CMD = 0x05 聊天消息时，自动回复 CMD = 0x09 Client ACK
                    if (frame.command == 0x05.toByte()) {
                        sendClientAck(payloadText)
                        try {
                            val node = mapper.readTree(payloadText)
                            val s = if (node.has("senderId")) node.get("senderId").asText() else ""
                            val r = if (node.has("receiverId")) node.get("receiverId").asText() else ""
                            val c = if (node.has("content")) node.get("content").asText() else payloadText
                            messageCallback?.invoke(s, r, c)
                        } catch (e: Exception) {
                            messageCallback?.invoke("", "", payloadText)
                        }
                    }

                    listener?.onMessageReceived(frame, payloadText)

                } catch (e: Exception) {
                    if (isConnected.get()) {
                        disconnect("Connection error: ${e.message}")
                    }
                    break
                }
            }
        }, "im-kotlin-tcp-reader").apply { start() }
    }

    private fun startHeartbeatTimer() {
        heartbeatFuture?.cancel(true)
        heartbeatFuture = timerScheduler.scheduleAtFixedRate({
            if (isConnected.get()) {
                try {
                    val pingBytes = "PING".toByteArray(StandardCharsets.UTF_8)
                    sendFrame(ImProtocolFrame(command = 0x06, payload = pingBytes))
                } catch (e: Exception) {
                    disconnect("Heartbeat failed.")
                }
            }
        }, 20, 20, TimeUnit.SECONDS)
    }

    private fun sendClientAck(payloadText: String) {
        try {
            var msgId = payloadText
            if (payloadText.startsWith("{")) {
                val node = mapper.readTree(payloadText)
                if (node.has("msgId")) {
                    msgId = node.get("msgId").asText()
                }
            }
            val ackBytes = msgId.toByteArray(StandardCharsets.UTF_8)
            sendFrame(ImProtocolFrame(command = 0x09, payload = ackBytes))
        } catch (e: Exception) {}
    }

    @Synchronized
    @Throws(IOException::class)
    fun sendChatMessage(chatType: Int, targetId: String, content: String) {
        if (!isConnected.get()) throw IOException("TCP Socket is offline.")

        val json = """
            {
              "chatType": $chatType,
              "groupId": "${if (chatType == 1) targetId else ""}",
              "senderId": "$userId",
              "receiverId": "$targetId",
              "content": "$content"
            }
        """.trimIndent()

        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        sendFrame(ImProtocolFrame(command = 0x05, payload = bytes))
    }

    @Synchronized
    @Throws(IOException::class)
    fun requestOfflineSync(lastSeqId: Long) {
        if (!isConnected.get()) throw IOException("TCP Socket is offline.")

        val bytes = lastSeqId.toString().toByteArray(StandardCharsets.UTF_8)
        sendFrame(ImProtocolFrame(command = 0x0A, payload = bytes))
    }

    @Synchronized
    @Throws(IOException::class)
    fun sendFrame(frame: ImProtocolFrame) {
        output?.let {
            if (isConnected.get()) {
                frame.writeToStream(it)
            }
        }
    }

    fun disconnect(reason: String = "User logout") {
        if (isConnected.compareAndSet(true, false)) {
            heartbeatFuture?.cancel(true)
            closeSocket()
            listener?.onDisconnected(reason)
        }
    }

    private fun closeSocket() {
        try {
            input?.close()
            output?.close()
            socket?.close()
        } catch (e: Exception) {}
    }
}
