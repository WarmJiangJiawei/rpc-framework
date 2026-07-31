package org.ginger.im.client.network

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import java.io.InputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

/**
 * 业务微服务 (im-business) REST API 原生 HTTP 客户端
 * 支持用户注册、登录、单向删除好友、被拒收拦截校验、好友申请与列表接口
 *
 * @author ginger
 */
object ApiClient {

    private val executor = Executors.newCachedThreadPool()
    private val mapper = jacksonObjectMapper()

    interface ApiCallback<T> {
        fun onSuccess(result: T)
        fun onError(errorMsg: String)
    }

    /**
     * 1. 用户注册接口调用
     */
    fun register(
        baseUrl: String,
        userId: String,
        password: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/user/register"
                val params = "userId=${encode(userId)}&password=${encode(password)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Registration failed")
                }
            } catch (e: Exception) {
                callback.onError("Network error: ${e.message}")
            }
        }
    }

    /**
     * 2. 用户登录接口调用
     */
    fun login(
        baseUrl: String,
        userId: String,
        password: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/user/login"
                val params = "userId=${encode(userId)}&password=${encode(password)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Login failed")
                }
            } catch (e: Exception) {
                callback.onError("Network error: ${e.message}")
            }
        }
    }

    /**
     * 3. 单向删除好友
     */
    fun deleteFriend(
        baseUrl: String,
        userId: String,
        friendId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/friend/delete"
                val params = "userId=${encode(userId)}&friendId=${encode(friendId)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Delete friend failed")
                }
            } catch (e: Exception) {
                callback.onError("Delete friend error: ${e.message}")
            }
        }
    }

    /**
     * 4. 检查消息发送权限与被拒收关系
     */
    fun checkRelationship(
        baseUrl: String,
        senderId: String,
        targetId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/friend/check-relationship?senderId=${encode(senderId)}&targetId=${encode(targetId)}"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Check relationship error: ${e.message}")
            }
        }
    }

    /**
     * 5. 发起好友申请（带打招呼留言）
     */
    fun applyFriend(
        baseUrl: String,
        applicantId: String,
        targetId: String,
        greeting: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/friend/apply"
                val params = "applicantId=${encode(applicantId)}&targetId=${encode(targetId)}&greeting=${encode(greeting)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Apply friend failed")
                }
            } catch (e: Exception) {
                callback.onError("Apply friend error: ${e.message}")
            }
        }
    }

    /**
     * 6. 获取待处理的好友申请列表
     */
    fun getApplyList(
        baseUrl: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/friend/apply-list?userId=${encode(userId)}"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Get apply list error: ${e.message}")
            }
        }
    }

    /**
     * 7. 同意好友申请
     */
    fun acceptApply(
        baseUrl: String,
        applyId: Long,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/friend/accept"
                val params = "applyId=$applyId&userId=${encode(userId)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Accept apply failed")
                }
            } catch (e: Exception) {
                callback.onError("Accept apply error: ${e.message}")
            }
        }
    }

    /**
     * 8. 拒绝好友申请（带拒绝原因）
     */
    fun rejectApply(
        baseUrl: String,
        applyId: Long,
        userId: String,
        reason: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/friend/reject"
                val params = "applyId=$applyId&userId=${encode(userId)}&reason=${encode(reason)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Reject apply failed")
                }
            } catch (e: Exception) {
                callback.onError("Reject apply error: ${e.message}")
            }
        }
    }

    /**
     * 9. 获取好友列表
     */
    fun getFriendList(
        baseUrl: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/friend/list?userId=${encode(userId)}"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Get friend list error: ${e.message}")
            }
        }
    }

    /**
     * 10. 创建分布式群组
     */
    fun createGroup(
        baseUrl: String,
        groupId: String,
        members: List<String>,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/create?groupId=${encode(groupId)}"
                val bodyJson = mapper.writeValueAsString(members)
                val json = doPostJson(urlStr, bodyJson)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Create group error: ${e.message}")
            }
        }
    }

    /**
     * 11. 加入分布式群组
     */
    fun joinGroup(
        baseUrl: String,
        groupId: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/join"
                val params = "groupId=${encode(groupId)}&userId=${encode(userId)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Join group error: ${e.message}")
            }
        }
    }

    /**
     * 12. 获取群组详细信息与成员列表
     */
    fun getGroupDetail(
        baseUrl: String,
        groupId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/detail?groupId=${encode(groupId)}"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Get group detail error: ${e.message}")
            }
        }
    }

    /**
     * 13. 编辑/更新群公告
     */
    fun updateGroupAnnouncement(
        baseUrl: String,
        groupId: String,
        operatorId: String,
        announcement: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/announcement/update"
                val params = "groupId=${encode(groupId)}&operatorId=${encode(operatorId)}&announcement=${encode(announcement)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Update announcement failed")
                }
            } catch (e: Exception) {
                callback.onError("Update announcement error: ${e.message}")
            }
        }
    }

    /**
     * 14. 移出/踢出群成员
     */
    fun kickGroupMember(
        baseUrl: String,
        groupId: String,
        operatorId: String,
        targetUserId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/kick"
                val params = "groupId=${encode(groupId)}&operatorId=${encode(operatorId)}&targetUserId=${encode(targetUserId)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Kick member failed")
                }
            } catch (e: Exception) {
                callback.onError("Kick member error: ${e.message}")
            }
        }
    }

    /**
     * 15. 消息撤回 (2 分钟时限)
     */
    fun recallMessage(
        baseUrl: String,
        msgId: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/message/recall"
                val params = "msgId=${encode(msgId)}&userId=${encode(userId)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Recall message failed")
                }
            } catch (e: Exception) {
                callback.onError("Recall message error: ${e.message}")
            }
        }
    }

    /**
     * 16. 获取特定用户昵称/用户名信息
     */
    fun getUserInfo(
        baseUrl: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/user/info?userId=${encode(userId)}"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Get user info error: ${e.message}")
            }
        }
    }

    private fun doGet(urlStr: String): String {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 5000
        conn.readTimeout = 5000

        val code = conn.responseCode
        val stream: InputStream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    private fun doPostForm(urlStr: String, formData: String): String {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")

        OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
            writer.write(formData)
            writer.flush()
        }

        val code = conn.responseCode
        val stream: InputStream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    private fun doPostJson(urlStr: String, jsonBody: String): String {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")

        OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
            writer.write(jsonBody)
            writer.flush()
        }

        val code = conn.responseCode
        val stream: InputStream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    private fun encode(str: String): String {
        return URLEncoder.encode(str, StandardCharsets.UTF_8.name())
    }
}
