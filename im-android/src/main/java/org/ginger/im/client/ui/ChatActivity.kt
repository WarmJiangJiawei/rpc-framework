package org.ginger.im.client.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.ui.adapter.MessageAdapter
import org.ginger.im.client.viewmodel.ChatViewModel

/**
 * 微信 1:1 纯正风格聊天窗口 Activity
 * 右上角拥有标准微信好友资料/详情图标入口
 *
 * @author ginger
 */
class ChatActivity : AppCompatActivity() {

    private lateinit var tvChatTitle: TextView
    private lateinit var tvChatStatus: TextView
    private lateinit var rvMessages: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSendMsg: Button
    private lateinit var btnBack: TextView
    private lateinit var btnChatDetail: TextView

    private lateinit var adapter: MessageAdapter
    private lateinit var viewModel: ChatViewModel

    private var chatType: Int = 0
    private var targetId: String = "user_02"
    private var currentUserId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        currentUserId = intent.getStringExtra("userId") ?: ImTcpClient.userId
        chatType = intent.getIntExtra("chatType", 0)
        targetId = intent.getStringExtra("targetId") ?: "user_02"
        val title = intent.getStringExtra("title") ?: if (chatType == 1) "群聊 ($targetId)" else targetId

        tvChatTitle = findViewById(R.id.tv_chat_title)
        tvChatStatus = findViewById(R.id.tv_chat_status)
        rvMessages = findViewById(R.id.rv_messages)
        etInput = findViewById(R.id.et_input)
        btnSendMsg = findViewById(R.id.btn_send_msg)

        try {
            btnBack = findViewById(R.id.btn_back_chat)
            btnBack.setOnClickListener { finish() }
        } catch (e: Exception) {}

        // 右上角微信 1:1 好友资料与操作详情页入口
        try {
            btnChatDetail = findViewById(R.id.btn_chat_detail)
            btnChatDetail.text = if (chatType == 1) "👥" else "👤"
            btnChatDetail.setOnClickListener {
                if (chatType == 1) {
                    val intent = Intent(this, GroupDetailActivity::class.java).apply {
                        putExtra("currentUserId", currentUserId)
                        putExtra("groupId", targetId)
                    }
                    startActivity(intent)
                } else {
                    val intent = Intent(this, FriendProfileActivity::class.java).apply {
                        putExtra("currentUserId", currentUserId)
                        putExtra("friendId", targetId)
                        putExtra("friendNickname", title)
                    }
                    startActivity(intent)
                }
            }
        } catch (e: Exception) {}

        tvChatTitle.text = title

        adapter = MessageAdapter(onItemLongClick = { item ->
            if (item.isSentByMe && item.status != 3) {
                showRecallDialog(item)
            }
        })
        rvMessages.layoutManager = LinearLayoutManager(this)
        rvMessages.adapter = adapter

        viewModel = ViewModelProvider(this)[ChatViewModel::class.java]

        viewModel.connectionStatusLiveData.observe(this) { status ->
            tvChatStatus.text = status
        }

        viewModel.getMessagesForTarget(targetId).observe(this) { items ->
            adapter.setItems(items)
            if (items.isNotEmpty()) {
                rvMessages.smoothScrollToPosition(items.size - 1)
            }
        }

        btnSendMsg.setOnClickListener {
            val text = etInput.text.toString().trim()
            if (text.isEmpty()) {
                Toast.makeText(this, "请输入消息内容", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // 单聊拦截校验：判断对方是否已经单向删除了我
            if (chatType == 0) {
                ApiClient.checkRelationship(AppConfig.baseUrl, currentUserId, targetId, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        val canSend = result["canSend"] as? Boolean ?: true
                        runOnUiThread {
                            if (!canSend) {
                                // 对方已经把我删除了 -> 触发微信 1:1 红色感叹号❗与拒收小字提示
                                viewModel.addBlockedMessage(targetId, text, "消息已发出，但被对方拒收了。")
                            } else {
                                viewModel.sendChatMessage(chatType, targetId, text)
                            }
                            etInput.setText("")
                        }
                    }

                    override fun onError(errorMsg: String) {
                        runOnUiThread {
                            viewModel.sendChatMessage(chatType, targetId, text)
                            etInput.setText("")
                        }
                    }
                })
            } else {
                viewModel.sendChatMessage(chatType, targetId, text)
                etInput.setText("")
            }
        }
    }

    private fun showRecallDialog(item: ChatViewModel.ChatItem) {
        AlertDialog.Builder(this)
            .setTitle("↩️ 撤回消息")
            .setMessage("确定要撤回该条消息吗？")
            .setPositiveButton("撤回") { _, _ ->
                ApiClient.recallMessage(AppConfig.baseUrl, item.msgId, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        runOnUiThread {
                            viewModel.updateMessageStatus(item.msgId, 3)
                            Toast.makeText(this@ChatActivity, "已撤回消息", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onError(errorMsg: String) {
                        runOnUiThread { Toast.makeText(this@ChatActivity, "撤回失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                    }
                })
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
