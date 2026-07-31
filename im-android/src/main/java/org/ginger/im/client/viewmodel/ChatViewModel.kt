package org.ginger.im.client.viewmodel

import android.app.Application
import androidx.lifecycle.*
import androidx.lifecycle.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.ginger.im.client.db.AppLocalDatabase
import org.ginger.im.client.db.LocalMessageEntity
import org.ginger.im.client.network.ImTcpClient
import java.util.UUID

/**
 * 带有 Room 本地离线持久化与断网秒开能力的 ChatViewModel
 *
 * @author ginger
 */
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppLocalDatabase.getInstance(application)
    private val messageDao = db.messageDao()

    private val _connectionStatusLiveData = MutableLiveData<String>()
    val connectionStatusLiveData: LiveData<String> get() = _connectionStatusLiveData

    private val _isConnectedLiveData = MutableLiveData<Boolean>()
    val isConnectedLiveData: LiveData<Boolean> get() = _isConnectedLiveData

    // 用于给 UI 订阅的实时消息数据
    val allLocalMessages: LiveData<List<LocalMessageEntity>> = messageDao.getAllMessages()

    init {
        // 绑定 TCP 下行推送，收到新消息时立即写入 Room 数据库
        ImTcpClient.setMessageListener { sender, receiver, bodyContent ->
            viewModelScope.launch(Dispatchers.IO) {
                val entity = LocalMessageEntity(
                    msgId = UUID.randomUUID().toString(),
                    senderId = sender,
                    receiverId = receiver,
                    content = bodyContent,
                    isSentByMe = sender == ImTcpClient.userId,
                    status = 1
                )
                messageDao.insertMessage(entity)
            }
        }

        ImTcpClient.setConnectionListener { connected, status ->
            _isConnectedLiveData.postValue(connected)
            _connectionStatusLiveData.postValue(status)
        }

        _isConnectedLiveData.value = ImTcpClient.isConnected.get()
    }

    fun connect(host: String, port: Int, token: String, userId: String = "") {
        _connectionStatusLiveData.postValue("连接中...")
        ImTcpClient.connect(host, port, token, userId)
    }

    /**
     * 按 targetId 获取 Room 本地数据库中的全部历史消息 LiveData (断网无视网络，秒开)
     */
    fun getMessagesForTarget(targetId: String): LiveData<List<ChatItem>> {
        val currentUserId = ImTcpClient.userId
        return messageDao.getMessagesForTarget(currentUserId, targetId).map { list ->
            list.map { entity ->
                ChatItem(
                    msgId = entity.msgId,
                    senderId = entity.senderId,
                    receiverId = entity.receiverId,
                    content = entity.content,
                    isSentByMe = entity.isSentByMe,
                    status = entity.status
                )
            }
        }
    }

    /**
     * 发送聊天消息：第一时间存 Room 本地，状态为 0 (发送中)，TCP 成功后更新状态
     */
    fun sendChatMessage(chatType: Int, targetId: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val msgId = UUID.randomUUID().toString()
            val entity = LocalMessageEntity(
                msgId = msgId,
                senderId = ImTcpClient.userId,
                receiverId = targetId,
                content = content,
                chatType = chatType,
                isSentByMe = true,
                status = 0 // 0-发送中
            )
            messageDao.insertMessage(entity)

            try {
                ImTcpClient.sendChatMessage(chatType, targetId, content)
                // TCP 发送成功，更新为 1-已送达
                messageDao.updateStatus(msgId, 1)
            } catch (e: Exception) {
                _connectionStatusLiveData.postValue("发送失败: ${e.message}")
            }
        }
    }

    /**
     * 好友被拒收/单向删除拦截处理：落 Room 数据库状态设为 2 (被拒收)
     */
    fun addBlockedMessage(targetId: String, content: String, reasonText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = LocalMessageEntity(
                msgId = UUID.randomUUID().toString(),
                senderId = ImTcpClient.userId,
                receiverId = targetId,
                content = content,
                isSentByMe = true,
                status = 2 // 2-被拒收
            )
            messageDao.insertMessage(entity)
        }
    }

    /**
     * 更新本地消息状态 (例如: 3-已撤回)
     */
    fun updateMessageStatus(msgId: String, status: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            messageDao.updateStatus(msgId, status)
        }
    }

    data class ChatItem(
        val msgId: String,
        val senderId: String,
        val receiverId: String,
        val content: String,
        val isSentByMe: Boolean,
        val status: Int = 1 // 0-发送中, 1-已送达, 2-被拒收
    )
}
