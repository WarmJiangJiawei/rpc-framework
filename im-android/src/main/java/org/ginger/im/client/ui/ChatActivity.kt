package org.ginger.im.client.ui

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.ui.adapter.MessageAdapter
import org.ginger.im.client.viewmodel.ChatViewModel

/**
 * Kotlin 架构 ChatActivity
 *
 * @author ginger
 */
class ChatActivity : AppCompatActivity() {

    private lateinit var tvChatTitle: TextView
    private lateinit var tvChatStatus: TextView
    private lateinit var rvMessages: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSendMsg: Button

    private lateinit var adapter: MessageAdapter
    private lateinit var viewModel: ChatViewModel

    private var chatType: Int = 0
    private var targetId: String = "token-B"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        chatType = intent.getIntExtra("chatType", 0)
        targetId = intent.getStringExtra("targetId") ?: "token-B"
        val title = intent.getStringExtra("title")

        tvChatTitle = findViewById(R.id.tv_chat_title)
        tvChatStatus = findViewById(R.id.tv_chat_status)
        rvMessages = findViewById(R.id.rv_messages)
        etInput = findViewById(R.id.et_input)
        btnSendMsg = findViewById(R.id.btn_send_msg)

        title?.let { tvChatTitle.text = it }

        adapter = MessageAdapter()
        rvMessages.layoutManager = LinearLayoutManager(this)
        rvMessages.adapter = adapter

        viewModel = ViewModelProvider(this)[ChatViewModel::class.java]

        viewModel.connectionStatusLiveData.observe(this) { status ->
            tvChatStatus.text = status
        }

        viewModel.messageListLiveData.observe(this) { items ->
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

            viewModel.sendChatMessage(chatType, targetId, text)
            etInput.setText("")
        }
    }
}
