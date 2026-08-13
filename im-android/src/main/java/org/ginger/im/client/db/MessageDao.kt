package org.ginger.im.client.db

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * Android 本地 Room 消息 Data Access Object
 *
 * @author ginger
 */
@Dao
interface MessageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(msg: LocalMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(msgs: List<LocalMessageEntity>)

    /**
     * 分页/实时按 targetId 查与指定好友或群组的所有聊天记录 (LiveData 响应式通知)
     */
    @Query("""
        SELECT * FROM local_messages 
        WHERE (senderId = :targetId AND receiverId = :currentUserId)
           OR (senderId = :currentUserId AND receiverId = :targetId)
           OR (senderId = :targetId)
           OR (receiverId = :targetId)
        ORDER BY timestamp ASC
    """)
    fun getMessagesForTarget(currentUserId: String, targetId: String): LiveData<List<LocalMessageEntity>>

    @Query("""
        SELECT * FROM local_messages 
        WHERE (senderId = :targetId AND receiverId = :currentUserId)
           OR (senderId = :currentUserId AND receiverId = :targetId)
           OR (senderId = :targetId)
           OR (receiverId = :targetId)
        ORDER BY timestamp ASC
    """)
    suspend fun getRawMessagesForTarget(currentUserId: String, targetId: String): List<LocalMessageEntity>

    /**
     * 更新消息发送状态 (0-发送中, 1-已送达, 2-被拒收)
     */
    @Query("UPDATE local_messages SET status = :status WHERE msgId = :msgId")
    suspend fun updateStatus(msgId: String, status: Int)

    /**
     * 标记消息为已撤回
     */
    @Query("UPDATE local_messages SET isRecalled = 1, msgType = 9, content = :recallTip WHERE msgId = :msgId")
    suspend fun markMessageRecalled(msgId: String, recallTip: String)

    /**
     * 标记消息为已读
     */
    @Query("UPDATE local_messages SET isRead = 1 WHERE msgId = :msgId")
    suspend fun markMessageRead(msgId: String)

    /**
     * 查询当前用户的所有消息（用于无网时恢复会话列表）
     */
    @Query("SELECT * FROM local_messages ORDER BY timestamp DESC")
    fun getAllMessages(): LiveData<List<LocalMessageEntity>>

    /**
     * 全局聊天记录全文搜索（按关键字匹配消息内容）
     */
    @Query("SELECT * FROM local_messages WHERE content LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchLocalMessages(query: String): LiveData<List<LocalMessageEntity>>

    @Query("SELECT * FROM local_messages WHERE content LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    suspend fun searchRawLocalMessages(query: String): List<LocalMessageEntity>
}

