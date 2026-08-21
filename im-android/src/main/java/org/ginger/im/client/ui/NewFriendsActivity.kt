package org.ginger.im.client.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import kotlinx.coroutines.launch

/**
 * 微信式“新的朋友”好友申请审核 Activity
 * 包含：验证打招呼留言展示、同意申请、带原因拒绝申请
 *
 * @author ginger
 */
class NewFriendsActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnAddFriendTop: TextView
    private lateinit var rvApplyList: RecyclerView
    private var currentUserId: String = ""

    private val applyList = mutableListOf<ApplyModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_new_friends)

        currentUserId = intent.getStringExtra("userId") ?: ""

        btnBack = findViewById(R.id.btn_back_friends)
        btnAddFriendTop = findViewById(R.id.btn_add_friend_top)
        rvApplyList = findViewById(R.id.rv_apply_list)
        rvApplyList.layoutManager = LinearLayoutManager(this)

        btnBack.setOnClickListener { finish() }
        btnAddFriendTop.setOnClickListener { showAddFriendDialog() }

        loadApplyList()
    }

    private fun showAddFriendDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_friend, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnClose = dialogView.findViewById<TextView>(R.id.btn_close_dialog)
        val etFriendId = dialogView.findViewById<EditText>(R.id.et_dialog_friend_id)
        val etGreeting = dialogView.findViewById<EditText>(R.id.et_dialog_greeting)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_dialog_cancel)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btn_dialog_confirm)

        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            val friendId = etFriendId.text.toString().trim()
            val greeting = etGreeting.text.toString().trim()
            if (friendId.isNotEmpty()) {
                ApiClient.applyFriend(AppConfig.baseUrl, currentUserId, friendId, greeting, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        val applyMsg = greeting.ifEmpty { "你好，我是 $currentUserId，请求添加好友" }
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            try {
                                val db = org.ginger.im.client.db.AppLocalDatabase.getInstance(this@NewFriendsActivity)
                                db.messageDao().insertMessage(
                                    org.ginger.im.client.db.LocalMessageEntity(
                                        msgId = java.util.UUID.randomUUID().toString(),
                                        senderId = currentUserId,
                                        receiverId = friendId,
                                        content = applyMsg,
                                        isSentByMe = true,
                                        status = 1
                                    )
                                )
                            } catch (e: Exception) {}
                        }
                        runOnUiThread {
                            Toast.makeText(this@NewFriendsActivity, "好友申请已发送，等待对方验证", Toast.LENGTH_LONG).show()
                            dialog.dismiss()
                            loadApplyList()
                        }
                    }
                    override fun onError(errorMsg: String) {
                        runOnUiThread { Toast.makeText(this@NewFriendsActivity, "发送申请失败: $errorMsg", Toast.LENGTH_LONG).show() }
                    }
                })
            } else {
                Toast.makeText(this, "请输入对方的账号 ID", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private fun loadApplyList() {
        ApiClient.getApplyList(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                @Suppress("UNCHECKED_CAST")
                val list = result["applies"] as? List<Map<String, Any>> ?: emptyList()
                applyList.clear()

                for (map in list) {
                    applyList.add(
                        ApplyModel(
                            applyId = (map["applyId"] as Number).toLong(),
                            applicantId = map["applicantId"]?.toString() ?: "",
                            applicantNickname = map["applicantNickname"]?.toString() ?: "",
                            greeting = map["greeting"]?.toString() ?: "",
                            status = (map["status"] as Number).toInt(),
                            rejectReason = map["rejectReason"]?.toString() ?: ""
                        )
                    )
                }

                runOnUiThread {
                    rvApplyList.adapter = ApplyAdapter(applyList,
                        onAccept = { apply -> handleAccept(apply) },
                        onReject = { apply -> showRejectDialog(apply) }
                    )
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread { Toast.makeText(this@NewFriendsActivity, "加载申请失败: $errorMsg", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    private fun handleAccept(apply: ApplyModel) {
        ApiClient.acceptApply(AppConfig.baseUrl, apply.applyId, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val greetingText = result["greetingText"]?.toString() ?: "我通过了你的朋友验证请求，现在我们可以开始聊天了"
                val applicantId = apply.applicantId

                val applyGreeting = apply.greeting.ifEmpty { "你好，我是 $applicantId，请求添加好友" }

                // 1. 同意者 (User B) 本地 Room 数据库写入 2 条开场消息:
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        val db = org.ginger.im.client.db.AppLocalDatabase.getInstance(this@NewFriendsActivity)
                        
                        // (1) 对方 (User A 申请人) 发给我的好友打招呼消息 (在左侧气泡)
                        val msgFromApplicant = org.ginger.im.client.db.LocalMessageEntity(
                            msgId = java.util.UUID.randomUUID().toString(),
                            senderId = applicantId,
                            receiverId = currentUserId,
                            content = applyGreeting,
                            isSentByMe = false,
                            status = 1
                        )
                        db.messageDao().insertMessage(msgFromApplicant)

                        // (2) 我 (User B 同意者) 回复对方的通过验证消息 (在右侧气泡)
                        val msgFromMe = org.ginger.im.client.db.LocalMessageEntity(
                            msgId = java.util.UUID.randomUUID().toString(),
                            senderId = currentUserId,
                            receiverId = applicantId,
                            content = greetingText,
                            isSentByMe = true,
                            status = 1
                        )
                        db.messageDao().insertMessage(msgFromMe)
                    } catch (e: Exception) {}
                }

                // 2. 长连接推送给申请发起者 (User A)，将 B 的同意验证回复推送给 A
                try {
                    ImTcpClient.sendChatMessage(0, applicantId, greetingText)
                } catch (e: Exception) {}

                runOnUiThread {
                    Toast.makeText(this@NewFriendsActivity, "已同意 $applicantId 的好友申请", Toast.LENGTH_SHORT).show()
                    loadApplyList()
                }
            }
            override fun onError(errorMsg: String) {
                runOnUiThread { Toast.makeText(this@NewFriendsActivity, "同意失败: $errorMsg", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    private fun showRejectDialog(apply: ApplyModel) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_reject_reason, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnClose = dialogView.findViewById<TextView>(R.id.btn_close_reject_dialog)
        val etReason = dialogView.findViewById<EditText>(R.id.et_dialog_reject_reason)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_reject_cancel)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btn_reject_confirm)

        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            val reason = etReason.text.toString().trim()
            ApiClient.rejectApply(AppConfig.baseUrl, apply.applyId, currentUserId, reason, object : ApiClient.ApiCallback<Map<String, Any>> {
                override fun onSuccess(result: Map<String, Any>) {
                    runOnUiThread {
                        Toast.makeText(this@NewFriendsActivity, "已拒绝 ${apply.applicantId} 的好友申请", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                        loadApplyList()
                    }
                }
                override fun onError(errorMsg: String) {
                    runOnUiThread { Toast.makeText(this@NewFriendsActivity, "拒绝失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                }
            })
        }

        dialog.show()
    }

    data class ApplyModel(
        val applyId: Long,
        val applicantId: String,
        val applicantNickname: String,
        val greeting: String,
        var status: Int, // 0-待处理, 1-已同意, 2-已拒绝
        var rejectReason: String
    )

    class ApplyAdapter(
        private val items: List<ApplyModel>,
        private val onAccept: (ApplyModel) -> Unit,
        private val onReject: (ApplyModel) -> Unit
    ) : RecyclerView.Adapter<ApplyAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvName: TextView = v.findViewById(R.id.tv_applicant_name)
            val tvGreeting: TextView = v.findViewById(R.id.tv_applicant_greeting)
            val layoutActions: View = v.findViewById(R.id.layout_action_buttons)
            val btnAccept: Button = v.findViewById(R.id.btn_accept_apply)
            val btnReject: Button = v.findViewById(R.id.btn_reject_apply)
            val tvStatusText: TextView = v.findViewById(R.id.tv_apply_status_text)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_friend_apply, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.tvName.text = "${item.applicantNickname} (${item.applicantId})"
            holder.tvGreeting.text = "💬 ${item.greeting}"

            when (item.status) {
                0 -> { // 待处理
                    holder.layoutActions.visibility = View.VISIBLE
                    holder.tvStatusText.visibility = View.GONE
                    holder.btnAccept.setOnClickListener { onAccept(item) }
                    holder.btnReject.setOnClickListener { onReject(item) }
                }
                1 -> { // 已同意
                    holder.layoutActions.visibility = View.GONE
                    holder.tvStatusText.visibility = View.VISIBLE
                    holder.tvStatusText.text = "已添加"
                    holder.tvStatusText.setTextColor(holder.itemView.context.resources.getColor(R.color.online_green, null))
                }
                2 -> { // 已拒绝
                    holder.layoutActions.visibility = View.GONE
                    holder.tvStatusText.visibility = View.VISIBLE
                    val reasonStr = if (item.rejectReason.isNotEmpty()) "已拒绝 (${item.rejectReason})" else "已拒绝"
                    holder.tvStatusText.text = reasonStr
                    holder.tvStatusText.setTextColor(holder.itemView.context.resources.getColor(R.color.offline_red, null))
                }
            }
        }

        override fun getItemCount(): Int = items.size
    }
}
