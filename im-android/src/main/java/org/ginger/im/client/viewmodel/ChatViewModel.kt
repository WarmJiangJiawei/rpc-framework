package org.ginger.im.client.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import org.ginger.im.client.model.ImProtocolFrame
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.network.MessageListener
import java.util.UUID

/**
 * Kotlin 架构 ChatViewModel
 *
 * @author ginger
 */
class ChatViewModel : ViewModel(), MessageListener {

    data class ChatItem(
        val msgId: String,
        val senderId: String,
        val content: String,
        val isSentByMe: Boolean,
        var status: Int // 0-发送中, 1-已送达/ACK, 2-风控拦截
    )

    private val _isConnectedLiveData = MutableLiveData(false)
    val isConnectedLiveData: LiveData<Boolean> get() = _isConnectedLiveData

    private val _connectionStatusLiveData = MutableLiveData("未连接")
    val connectionStatusLiveData: LiveData<String> get() = _connectionStatusLiveData

    private val _messageListLiveData = MutableLiveData<List<ChatItem>>(emptyList())
    val messageListLiveData: LiveData<List<ChatItem>> get() = _messageListLiveData

    init {
        ImTcpClient.listener = this
        _isConnectedLiveData.value = ImTcpClient.isConnected.get()
    }

    fun connect(host: String, port: Int, token: String) {
        _connectionStatusLiveData.postValue("连接中...")
        ImTcpClient.connect(host, port, token)
    }

    fun sendChatMessage(chatType: Int, targetId: String, content: String) {
        try {
            val item = ChatItem(
                msgId = UUID.randomUUID().toString(),
                senderId = ImTcpClient.userId,
                content = content,
                isSentByMe = true,
                status = 0
            )
            addMessageItem(item)

            ImTcpClient.sendChatMessage(chatType, targetId, content)
        } catch (e: Exception) {
            _connectionStatusLiveData.postValue("发送失败: ${e.message}")
        }
    }

    @Synchronized
    private fun addMessageItem(item: ChatItem) {
        val current = _messageListLiveData.value?.toMutableList() ?: mutableListOf()
        current.add(item)
        _messageListLiveData.postValue(current)
    }

    override fun onConnected(userId: String) {
        _isConnectedLiveData.postValue(true)
        _connectionStatusLiveData.postValue("已连接 ($userId)")
    }

    override fun onDisconnected(reason: String) {
        _isConnectedLiveData.postValue(false)
        _connectionStatusLiveData.postValue("断开连接: $reason")
    }

    override fun onMessageReceived(frame: ImProtocolFrame, payloadText: String) {
        when (frame.command) {
            0x03.toByte() -> {
                val item = ChatItem("blocked", "网关风控", payloadText, false, 2)
                addMessageItem(item)
            }
            0x04.toByte() -> {
                _connectionStatusLiveData.postValue("消息风控核查通过")
            }
            0x05.toByte() -> {
                val item = ChatItem("received", "对方", payloadText, false, 1)
                addMessageItem(item)
            }
            0x99.toByte() -> {
                _connectionStatusLiveData.postValue("网关接收回执已确认")
            }
        }
    }

    override fun onError(throwable: Throwable) {
        _connectionStatusLiveData.postValue("异常: ${throwable.message}")
    }
}
