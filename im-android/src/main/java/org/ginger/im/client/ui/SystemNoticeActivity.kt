package org.ginger.im.client.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.util.ThemeManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 微信 1:1 系统通知与安全广播中心 Activity
 *
 * @author ginger
 */
class SystemNoticeActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnClear: TextView
    private lateinit var rvNotices: RecyclerView

    private val noticeList = mutableListOf<SystemNoticeItem>()
    private var adapter: SystemNoticeAdapter? = null

    data class SystemNoticeItem(
        val id: String,
        val title: String,
        val content: String,
        val timeStr: String,
        val type: Int // 0-安全风控警告, 1-系统维护升级, 2-登录提醒
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_system_notice)

        btnBack = findViewById(R.id.btn_notice_back)
        btnClear = findViewById(R.id.btn_notice_clear)
        rvNotices = findViewById(R.id.rv_notice_list)

        btnBack.setOnClickListener { finish() }
        btnClear.setOnClickListener {
            noticeList.clear()
            adapter?.notifyDataSetChanged()
            Toast.makeText(this, "已清空系统通知记录", Toast.LENGTH_SHORT).show()
        }

        rvNotices.layoutManager = LinearLayoutManager(this)
        adapter = SystemNoticeAdapter(noticeList)
        rvNotices.adapter = adapter

        loadDefaultSystemNotices()
    }

    private fun loadDefaultSystemNotices() {
        val now = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date())
        noticeList.add(SystemNoticeItem("n1", "🛡️ 账号登录安全提醒", "系统检测到您的账号于 15:30 在 Android 客户端成功登录。若非本人操作，请及时前往设置修改密码！", now, 2))
        noticeList.add(SystemNoticeItem("n2", "⚠️ 风控防拦截通知", "系统已为您成功拦截一条包含涉嫌诈骗/违规关键词的高危消息，已自动保障您的通讯隐私安全。", "14:15", 0))
        noticeList.add(SystemNoticeItem("n3", "🚀 Ginger IM 2.0 架构升级完成", "分布式长连接网关与 ClickHouse 历史存储服务已平滑升级完毕，消息 E2E 延迟降低 40%！", "昨天 10:00", 1))
        adapter?.notifyDataSetChanged()
    }

    class SystemNoticeAdapter(
        private val list: List<SystemNoticeItem>
    ) : RecyclerView.Adapter<SystemNoticeAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvIcon: TextView = v.findViewById(R.id.tv_notice_icon)
            val tvTitle: TextView = v.findViewById(R.id.tv_notice_title)
            val tvTime: TextView = v.findViewById(R.id.tv_notice_time)
            val tvContent: TextView = v.findViewById(R.id.tv_notice_content)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_system_notice_cell, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            holder.tvTitle.text = item.title
            holder.tvTime.text = item.timeStr
            holder.tvContent.text = item.content
            holder.tvIcon.text = when (item.type) {
                0 -> "🚨"
                1 -> "📢"
                else -> "🔒"
            }
        }

        override fun getItemCount(): Int = list.size
    }
}
