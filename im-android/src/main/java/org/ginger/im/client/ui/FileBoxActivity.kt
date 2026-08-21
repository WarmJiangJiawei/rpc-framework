package org.ginger.im.client.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.ginger.im.client.R
import org.ginger.im.client.db.AppLocalDatabase
import org.ginger.im.client.db.LocalMessageEntity
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.util.ThemeManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 微信 1:1 聊天文件与媒体归档中心 Activity (图片/视频/文档文件/网页链接分类展示)
 *
 * @author ginger
 */
class FileBoxActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var etSearch: EditText
    private lateinit var tabImage: TextView
    private lateinit var tabFile: TextView
    private lateinit var tabLink: TextView
    private lateinit var rvFiles: RecyclerView

    private var currentUserId: String = ""
    private var currentCategory: Int = 0 // 0-图片/视频, 1-文档文件, 2-链接
    private val allFileMessages = mutableListOf<LocalMessageEntity>()
    private val displayFileMessages = mutableListOf<LocalMessageEntity>()
    private var adapter: FileBoxAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_file_box)

        currentUserId = intent.getStringExtra("currentUserId") ?: ImTcpClient.userId

        btnBack = findViewById(R.id.btn_file_box_back)
        etSearch = findViewById(R.id.et_search_file_box)
        tabImage = findViewById(R.id.tab_file_image)
        tabFile = findViewById(R.id.tab_file_document)
        tabLink = findViewById(R.id.tab_file_link)
        rvFiles = findViewById(R.id.rv_file_box_list)

        btnBack.setOnClickListener { finish() }

        rvFiles.layoutManager = LinearLayoutManager(this)
        adapter = FileBoxAdapter(displayFileMessages) { item ->
            Toast.makeText(this, "正在打开文件: ${item.content}", Toast.LENGTH_SHORT).show()
        }
        rvFiles.adapter = adapter

        tabImage.setOnClickListener { switchCategory(0) }
        tabFile.setOnClickListener { switchCategory(1) }
        tabLink.setOnClickListener { switchCategory(2) }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterCategoryFiles()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        loadLocalFiles()
    }

    private fun switchCategory(category: Int) {
        currentCategory = category
        val activeBg = android.graphics.Color.parseColor("#1AAD19")
        val inactiveBg = android.graphics.Color.parseColor("#CCCCCC")

        tabImage.setBackgroundColor(if (category == 0) activeBg else inactiveBg)
        tabFile.setBackgroundColor(if (category == 1) activeBg else inactiveBg)
        tabLink.setBackgroundColor(if (category == 2) activeBg else inactiveBg)

        filterCategoryFiles()
    }

    private fun loadLocalFiles() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val db = AppLocalDatabase.getInstance(this@FileBoxActivity)
                val msgs = db.messageDao().searchRawLocalMessages("http")
                runOnUiThread {
                    allFileMessages.clear()
                    allFileMessages.addAll(msgs)
                    if (allFileMessages.isEmpty()) {
                        // 预置默认媒体模拟条目
                        allFileMessages.add(LocalMessageEntity(msgId = "f1", senderId = "user_02", receiverId = currentUserId, content = "📷 [图片] (http://localhost:9000/ginger-im/img1.jpg)", isSentByMe = false, status = 1))
                        allFileMessages.add(LocalMessageEntity(msgId = "f2", senderId = currentUserId, receiverId = "user_02", content = "📁 [文件] Ginger_IM_架构设计.pdf (2.4MB) (http://localhost:9000/ginger-im/doc1.pdf)", isSentByMe = true, status = 1))
                        allFileMessages.add(LocalMessageEntity(msgId = "f3", senderId = "user_02", receiverId = currentUserId, content = "🔗 [链接] 高并发 IM 网关调优手册 (https://ginger-im.org/guide)", isSentByMe = false, status = 1))
                    }
                    filterCategoryFiles()
                }
            } catch (e: Exception) {}
        }
    }

    private fun filterCategoryFiles() {
        displayFileMessages.clear()
        val query = etSearch.text.toString().trim().lowercase()

        val filtered = allFileMessages.filter { msg ->
            val c = msg.content.lowercase()
            val matchCategory = when (currentCategory) {
                0 -> c.contains("图片") || c.contains(".jpg") || c.contains(".png")
                1 -> c.contains("文件") || c.contains(".pdf") || c.contains(".doc") || c.contains(".zip")
                2 -> c.contains("链接") || (c.contains("http") && !c.contains(".jpg") && !c.contains(".png") && !c.contains(".pdf"))
                else -> true
            }
            matchCategory && (query.isEmpty() || c.contains(query) || msg.senderId.lowercase().contains(query))
        }

        displayFileMessages.addAll(filtered)
        adapter?.notifyDataSetChanged()
    }

    class FileBoxAdapter(
        private val list: List<LocalMessageEntity>,
        private val onItemClick: (LocalMessageEntity) -> Unit
    ) : RecyclerView.Adapter<FileBoxAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvIcon: TextView = v.findViewById(R.id.tv_file_box_icon)
            val tvName: TextView = v.findViewById(R.id.tv_file_box_name)
            val tvSender: TextView = v.findViewById(R.id.tv_file_box_sender)
            val tvTime: TextView = v.findViewById(R.id.tv_file_box_time)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_file_box_cell, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            val content = item.content
            holder.tvName.text = content
            holder.tvSender.text = "来自: ${item.senderId}"
            holder.tvTime.text = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(item.timestamp))

            holder.tvIcon.text = when {
                content.contains("图片") || content.contains(".jpg") -> "🖼️"
                content.contains("文件") || content.contains(".pdf") -> "📁"
                else -> "🔗"
            }

            holder.itemView.setOnClickListener { onItemClick(item) }
        }

        override fun getItemCount(): Int = list.size
    }
}
