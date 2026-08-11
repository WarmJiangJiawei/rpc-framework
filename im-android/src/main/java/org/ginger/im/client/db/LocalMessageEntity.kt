package org.ginger.im.client.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Android 本地 Room 消息离线持久化 Entity
 *
 * @author ginger
 */
@Entity(
    tableName = "local_messages",
    indices = [
        Index(value = ["msgId"], unique = true),
        Index(value = ["senderId", "receiverId"])
    ]
)
data class LocalMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val msgId: String,
    val senderId: String,
    val receiverId: String,
    val content: String,
    val chatType: Int = 0, // 0-单聊, 1-群聊
    val msgType: Int = 0, // 0-文本, 1-图片, 2-语音, 3-视频, 8-引用, 9-撤回
    val mediaUrl: String? = null,
    val audioDuration: Int = 0,
    val quoteMsgId: String? = null,
    val quoteContent: String? = null,
    val isSentByMe: Boolean,
    val status: Int = 1, // 0-发送中, 1-已送达, 2-被拒收
    val isRecalled: Boolean = false,
    val isRead: Boolean = false,
    val atUserIds: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

