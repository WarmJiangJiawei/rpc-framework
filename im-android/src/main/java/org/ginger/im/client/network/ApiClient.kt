package org.ginger.im.client.network

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import java.io.InputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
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

    private const val USE_MOCK = false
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
    /**
     * 10. 创建商业级分布式群组 (微信 1:1)
     */
    fun createGroup(
        baseUrl: String,
        ownerId: String,
        groupName: String,
        members: List<String>,
        callback: ApiCallback<Map<String, Any>>
    ) {
        createGroup(baseUrl, "", groupName, ownerId, members, callback)
    }

    fun createGroup(
        baseUrl: String,
        groupId: String,
        groupName: String,
        ownerId: String,
        members: List<String>,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/create"
                val payloadMap = mapOf(
                    "groupId" to groupId,
                    "ownerId" to ownerId,
                    "groupName" to groupName,
                    "initialMembers" to members
                )
                val bodyJson = mapper.writeValueAsString(payloadMap)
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
     * 批量拉好友入群
     */
    fun addGroupMembers(
        baseUrl: String,
        groupId: String,
        operatorId: String,
        memberIds: List<String>,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/add-members?groupId=${encode(groupId)}&operatorId=${encode(operatorId)}"
                val bodyJson = mapper.writeValueAsString(memberIds)
                val json = doPostJson(urlStr, bodyJson)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Add group members error: ${e.message}")
            }
        }
    }

    /**
     * 修改群聊名称
     */
    fun updateGroupName(
        baseUrl: String,
        groupId: String,
        operatorId: String,
        groupName: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/update-name"
                val params = "groupId=${encode(groupId)}&operatorId=${encode(operatorId)}&groupName=${encode(groupName)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Update group name error: ${e.message}")
            }
        }
    }

    /**
     * 退出或解散群聊
     */
    fun leaveGroup(
        baseUrl: String,
        groupId: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/leave"
                val params = "groupId=${encode(groupId)}&userId=${encode(userId)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Leave group error: ${e.message}")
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
     * 获取指定用户信息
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

    /**
     * 更新个人资料 (昵称、头像、签名、性别)
     */
    fun updateUserProfile(
        baseUrl: String,
        userId: String,
        nickname: String,
        avatar: String,
        signature: String,
        gender: Int,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/user/update-profile"
                val params = "userId=${encode(userId)}&nickname=${encode(nickname)}&avatar=${encode(avatar)}&signature=${encode(signature)}&gender=$gender"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Update profile failed")
                }
            } catch (e: Exception) {
                callback.onError("Update profile error: ${e.message}")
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
     * 重载支持 File 文件直接上传
     */
    fun uploadMediaFile(
        baseUrl: String,
        file: java.io.File,
        callback: ApiCallback<Map<String, Any>>
    ) {
        val bytes = file.readBytes()
        uploadMediaFile(baseUrl, bytes, file.name, "image/jpeg", callback)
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

    /**
     * 17. 获取用户加入的群聊列表
     */
    fun getMyGroups(
        baseUrl: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/my-groups?userId=${encode(userId)}"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Get my groups error: ${e.message}")
            }
        }
    }

    /**
     * 拉取当前用户可用的表情包与贴纸列表 (含全员通用包与专属授权包)
     */
    fun fetchMyStickers(
        baseUrl: String,
        userId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/sticker/my-packs?userId=${encode(userId)}"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Fetch my stickers error: ${e.message}")
            }
        }
    }



    private fun doPostJson(urlStr: String, jsonBody: String): String {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")

        OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
            writer.write(jsonBody)
            writer.flush()
        }

        val code = conn.responseCode
        val stream: InputStream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    /**
     * 上传图片/拍照/文件到后端 MinIO 存储服务 REST 接口 (/api/business/file/upload)
     */
    fun uploadMediaFile(
        baseUrl: String,
        fileBytes: ByteArray,
        fileName: String,
        mimeType: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val boundary = "---AndroidUploadBoundary" + System.currentTimeMillis()
                val url = URL("$baseUrl/api/business/file/upload")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 20000
                conn.readTimeout = 20000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

                val out = conn.outputStream
                val writer = PrintWriter(OutputStreamWriter(out, StandardCharsets.UTF_8), true)

                writer.append("--$boundary\r\n")
                writer.append("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                writer.append("Content-Type: $mimeType\r\n\r\n")
                writer.flush()

                out.write(fileBytes)
                out.flush()

                writer.append("\r\n--$boundary--\r\n")
                writer.flush()

                val code = conn.responseCode
                val stream: InputStream = if (code in 200..299) conn.inputStream else conn.errorStream
                val json = stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }

                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Upload media failed: ${e.message}")
            }
        }
    }

    /**
     * 转让群主
     */
    fun transferGroupOwner(
        baseUrl: String,
        groupId: String,
        currentOwnerId: String,
        newOwnerId: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/transfer-owner"
                val params = "groupId=${encode(groupId)}&currentOwnerId=${encode(currentOwnerId)}&newOwnerId=${encode(newOwnerId)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Transfer owner failed")
                }
            } catch (e: Exception) {
                callback.onError("Transfer owner error: ${e.message}")
            }
        }
    }

    /**
     * 切换全员禁言状态
     */
    fun toggleGroupMute(
        baseUrl: String,
        groupId: String,
        operatorId: String,
        isMuted: Int,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/toggle-mute"
                val params = "groupId=${encode(groupId)}&operatorId=${encode(operatorId)}&isMuted=$isMuted"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Toggle mute failed")
                }
            } catch (e: Exception) {
                callback.onError("Toggle mute error: ${e.message}")
            }
        }
    }

    /**
     * 工业级大厂标准：0ms 极速从 Redis ZSet 热数据缓存中拉取最近历史消息
     */
    fun fetchRecentHotMessages(
        baseUrl: String,
        chatType: Int,
        userId: String,
        targetId: String,
        limit: Int = 50,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/message/recent-hot?chatType=$chatType&userId=${encode(userId)}&targetId=${encode(targetId)}&limit=$limit"
                val json = doGet(urlStr)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Fetch recent hot messages error: ${e.message}")
            }
        }
    }

    /**
     * 调用大模型生成 AI 群聊智能摘要
     */
    fun generateAiGroupSummary(
        baseUrl: String,
        groupId: String,
        userId: String,
        unreadCount: Int,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/ai/group-summary"
                val params = "groupId=${encode(groupId)}&userId=${encode(userId)}&unreadCount=$unreadCount"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Generate AI summary failed")
                }
            } catch (e: Exception) {
                callback.onError("Generate AI summary error: ${e.message}")
            }
        }
    }

    /**
     * 更新群组 AI 摘要触发门槛
     */
    fun updateAiSummaryThreshold(
        baseUrl: String,
        groupId: String,
        operatorId: String,
        threshold: Int,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/group/update-ai-threshold"
                val params = "groupId=${encode(groupId)}&operatorId=${encode(operatorId)}&threshold=$threshold"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                if (map["success"] == true) {
                    callback.onSuccess(map)
                } else {
                    callback.onError(map["message"]?.toString() ?: "Update threshold failed")
                }
            } catch (e: Exception) {
                callback.onError("Update threshold error: ${e.message}")
            }
        }
    }

    /**
     * 工业级长文本拼音/拆字/NLP 语义前置风控预检
     */
    fun auditTextRisk(
        baseUrl: String,
        text: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/risk/audit-text"
                val params = "text=${encode(text)}"
                val json = doPostForm(urlStr, params)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Risk audit error: ${e.message}")
            }
        }
    }

    /**
     * AI 智能小助手对话接口
     */
    fun chatWithAi(
        baseUrl: String,
        prompt: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/ai/chat"
                val bodyJson = mapper.writeValueAsString(mapOf("prompt" to prompt))
                val json = doPostJson(urlStr, bodyJson)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("AI Chat error: ${e.message}")
            }
        }
    }

    /**
     * 语音转文字智能识别接口
     */
    fun voiceToText(
        baseUrl: String,
        voiceUrl: String,
        callback: ApiCallback<Map<String, Any>>
    ) {
        executor.submit {
            try {
                val urlStr = "$baseUrl/api/business/ai/voice-to-text"
                val bodyJson = mapper.writeValueAsString(mapOf("voiceUrl" to voiceUrl))
                val json = doPostJson(urlStr, bodyJson)
                @Suppress("UNCHECKED_CAST")
                val map = mapper.readValue(json, Map::class.java) as Map<String, Any>
                callback.onSuccess(map)
            } catch (e: Exception) {
                callback.onError("Voice to text error: ${e.message}")
            }
        }
    }

    private fun encode(str: String): String {
        return URLEncoder.encode(str, StandardCharsets.UTF_8.name())
    }
}
