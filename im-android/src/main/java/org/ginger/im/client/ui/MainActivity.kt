package org.ginger.im.client.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import org.ginger.im.client.R
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.viewmodel.ChatViewModel

/**
 * Kotlin 架构 MainActivity
 *
 * @author ginger
 */
class MainActivity : AppCompatActivity() {

    private lateinit var tvMainStatus: TextView
    private lateinit var btnOpenSingleChat: View
    private lateinit var btnOpenGroupChat: View
    private lateinit var btnSyncOffline: Button

    private lateinit var viewModel: ChatViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvMainStatus = findViewById(R.id.tv_main_status)
        btnOpenSingleChat = findViewById(R.id.btn_open_single_chat)
        btnOpenGroupChat = findViewById(R.id.btn_open_group_chat)
        btnSyncOffline = findViewById(R.id.btn_sync_offline)

        viewModel = ViewModelProvider(this)[ChatViewModel::class.java]

        viewModel.connectionStatusLiveData.observe(this) { status ->
            tvMainStatus.text = status
        }

        btnOpenSingleChat.setOnClickListener {
            val intent = Intent(this, ChatActivity::class.java).apply {
                putExtra("chatType", 0) // 单聊
                putExtra("targetId", "token-B")
                putExtra("title", "单聊 (Target: token-B)")
            }
            startActivity(intent)
        }

        btnOpenGroupChat.setOnClickListener {
            val intent = Intent(this, ChatActivity::class.java).apply {
                putExtra("chatType", 1) // 群聊
                putExtra("targetId", "group-101")
                putExtra("title", "分布式大群聊 (group-101)")
            }
            startActivity(intent)
        }

        btnSyncOffline.setOnClickListener {
            try {
                ImTcpClient.requestOfflineSync(0)
                Toast.makeText(this, "已发送 CMD=0x0A 离线消息拉取请求", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "触发失败: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
