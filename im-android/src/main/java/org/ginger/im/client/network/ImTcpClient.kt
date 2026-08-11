package org.ginger.im.client.network

import com.fasterxml.jackson.databind.ObjectMapper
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
 * Android IM Netty 长连接 TCP 客户端 (支持强踢下线与风控拦截)
 *
 * @author ginger
 */
object ImTcpClient {

    private const val TAG = "ImTcpClient"

    var host: String = "localhost"
    var port: Int = 52025
    var token: String = ""
    var userId: String = ""
    var isKickedOut: Boolean = false

    val isConnected = AtomicBoolean(false)
    val isConnecting = AtomicBoolean(false)

    var listener: MessageListener? = null
    var messageCallback: ((String, String, String) -> Unit)? = null
    var connectionCallback: ((Boolean, String) -> Unit)? = null
    var kickoutCallback: ((String) -> Unit)? = null

    fun setMessageListener(callback: (String, String, String) -> Unit) {
        this.messageCallback = callback
    }

    fun setConnectionListener(callback: (Boolean, String) -> Unit) {
        this.connectionCallback = callback
    }

    fun setOnKickoutListener(callback: (String) -> Unit) {
        this.kickoutCallback = callback
    }

    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null

    private var readThread: Thread? = null
    private val timerScheduler: ScheduledExecutorService = Executors.newScheduledThreadPool(2)
    private var heartbeatFuture: ScheduledFuture<*>? = null

    private val mapper = ObjectMapper()

    interface MessageListener {
        fun onConnected(userId: String)
        fun onMessageReceived(frame: ImProtocolFrame, payload: String)
        fun onError(e: Exception)
    }

    fun resetKickoutState() {
        isKickedOut = false
    }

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

        // 重新发起登录/连接时，清空强踢下线标志，允许重新建立连接
        isKickedOut = false

        if (isConnecting.get() || isConnected.get()) return

        isConnecting.set(true)
        Executors.newSingleThreadExecutor().submit { doConnect() }
    }

    private fun doConnect() {
        try {
            socket = Socket(host, port)
            socket?.tcpNoDelay = true
            input = DataInputStream(socket!!.getInputStream())
            output = DataOutputStream(socket!!.getOutputStream())

            // 1. 发送 CMD = 0x01 鉴权包
            val authJson = """
                {
                  "token": "$token",
                  "userId": "$userId",
                  "clientType": "ANDROID"
                }
            """.trimIndent()
            val authBytes = authJson.toByteArray(StandardCharsets.UTF_8)
            sendFrame(ImProtocolFrame(command = 0x01, payload = authBytes))

            // 2. 读取服务端 0x02 鉴权 ACK 回执
            val ackFrame = ImProtocolFrame.readFromStream(input!!)
            if (ackFrame.command == 0x02.toByte()) {
                isConnected.set(true)
                isConnecting.set(false)

                listener?.onConnected(userId)
                connectionCallback?.invoke(true, "● 在线")

                startReadLoop()
                startHeartbeatTimer()
            } else {
                throw IOException("Authentication failed on IM Gateway. Code: ${ackFrame.command}")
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

                    // 拦截 CMD = 0x08 Pong 心跳
                    if (frame.command == 0x08.toByte()) continue

                    // 收到强踢信令 (CMD 0x98 / 0x09 带踢下线或 KICK_OUT) -> 强行断连并跳转登录页
                    if (frame.command == 0x98.toByte() || frame.command == 0x07.toByte() || payloadText.contains("KICK_OUT") || payloadText.contains("踢下线")) {
                        isKickedOut = true
                        var reason = "您因违反企业安全合规协议，已被管理员强制踢下线！"
                        if (payloadText.contains("reason")) {
                            try {
                                val node = mapper.readTree(payloadText)
                                if (node.has("reason")) {
                                    reason = node.get("reason").asText()
                                }
                            } catch (e: Exception) {}
                        } else if (payloadText.isNotEmpty() && !payloadText.startsWith("{")) {
                            reason = payloadText
                        }

                        disconnect("已被管理员强制踢下线: $reason")
                        connectionCallback?.invoke(false, "● 已被强制下线")
                        kickoutCallback?.invoke(reason)
                        break
                    }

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
        if (isKickedOut) {
            throw IOException("您已被管理员强制下线，无法发送消息！")
        }
        if (!isConnected.get()) {
            throw IOException("TCP 网络未连接，无法发送消息。")
        }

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
    private fun sendFrame(frame: ImProtocolFrame) {
        output?.let {
            frame.writeToStream(it)
            it.flush()
        }
    }

    fun disconnect(reason: String = "Client disconnect") {
        isConnected.set(false)
        isConnecting.set(false)
        heartbeatFuture?.cancel(true)
        closeSocket()
        connectionCallback?.invoke(false, "● 未连接")
    }

    private fun closeSocket() {
        try {
            input?.close()
            output?.close()
            socket?.close()
        } catch (e: Exception) {}
        input = null
        output = null
        socket = null
    }
}
