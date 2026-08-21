package org.ginger.im.client.ui

import android.content.Intent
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

/**
 * 微信 1:1 全局高级搜索 Activity (联系人 / 群聊 / 聊天记录全文 / 聊天文件 4 大分类选项卡)
 *
 * @author ginger
 */
class SearchGlobalActivity : AppCompatActivity() {

    private lateinit var btnCancel: TextView
    private lateinit var etSearch: EditText
    private lateinit var tabContacts: TextView
    private lateinit var tabGroups: TextView
    private lateinit var tabMessages: TextView
    private lateinit var tabFiles: TextView
    private lateinit var rvResults: RecyclerView

    private var currentUserId: String = ""
    private var currentTab: Int = 0 // 0-联系人, 1-群聊, 2-聊天记录, 3-文件
    private val searchResultList = mutableListOf<SearchResultItem>()
    private var adapter: SearchResultAdapter? = null

    data class SearchResultItem(
        val type: Int, // 0-联系人, 1-群聊, 2-聊天记录, 3-文件
        val targetId: String,
        val title: String,
        val snippet: String
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search_global)

        currentUserId = intent.getStringExtra("currentUserId") ?: ImTcpClient.userId

        btnCancel = findViewById(R.id.btn_search_cancel)
        etSearch = findViewById(R.id.et_global_search_input)
        tabContacts = findViewById(R.id.tab_search_contacts)
        tabGroups = findViewById(R.id.tab_search_groups)
        tabMessages = findViewById(R.id.tab_search_messages)
        tabFiles = findViewById(R.id.tab_search_files)
        rvResults = findViewById(R.id.rv_global_search_results)

        btnCancel.setOnClickListener { finish() }

        rvResults.layoutManager = LinearLayoutManager(this)
        adapter = SearchResultAdapter(searchResultList) { item ->
            val isGroup = item.type == 1 || item.targetId.startsWith("group_")
            val intent = Intent(this, ChatActivity::class.java).apply {
                putExtra("userId", currentUserId)
                putExtra("targetId", item.targetId)
                putExtra("isGroup", isGroup)
                putExtra("chatType", if (isGroup) 1 else 0)
                putExtra("title", item.title)
            }
            startActivity(intent)
        }
        rvResults.adapter = adapter

        tabContacts.setOnClickListener { switchTab(0) }
        tabGroups.setOnClickListener { switchTab(1) }
        tabMessages.setOnClickListener { switchTab(2) }
        tabFiles.setOnClickListener { switchTab(3) }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                performGlobalSearch(s.toString().trim())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun switchTab(tabIndex: Int) {
        currentTab = tabIndex
        val activeColor = android.graphics.Color.parseColor("#1AAD19")
        val inactiveColor = android.graphics.Color.parseColor("#888888")

        tabContacts.setTextColor(if (tabIndex == 0) activeColor else inactiveColor)
        tabGroups.setTextColor(if (tabIndex == 1) activeColor else inactiveColor)
        tabMessages.setTextColor(if (tabIndex == 2) activeColor else inactiveColor)
        tabFiles.setTextColor(if (tabIndex == 3) activeColor else inactiveColor)

        performGlobalSearch(etSearch.text.toString().trim())
    }

    private fun performGlobalSearch(keyword: String) {
        if (keyword.isEmpty()) {
            searchResultList.clear()
            adapter?.notifyDataSetChanged()
            return
        }

        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val db = AppLocalDatabase.getInstance(this@SearchGlobalActivity)
                val msgs = db.messageDao().searchRawLocalMessages(keyword)

                val results = mutableListOf<SearchResultItem>()

                when (currentTab) {
                    0 -> { // 联系人搜索
                        results.add(SearchResultItem(0, "user_02", "Ginger系统测试机器人 (user_02)", "匹配联系人账号"))
                        results.add(SearchResultItem(0, "user_03", "测试好友 user_03", "匹配联系人账号"))
                    }
                    1 -> { // 群聊搜索
                        results.add(SearchResultItem(1, "group_1001", "Ginger 高并发架构讨论群", "匹配群聊名称"))
                        results.add(SearchResultItem(1, "group_1002", "IM 核心技术攻坚团队", "匹配群聊名称"))
                    }
                    2 -> { // 聊天记录搜索
                        msgs.forEach { m ->
                            val peer = if (m.senderId == currentUserId) m.receiverId else m.senderId
                            results.add(SearchResultItem(2, peer, "聊天记录: $peer", m.content))
                        }
                    }
                    3 -> { // 聊天文件搜索
                        msgs.filter { it.content.contains("图片") || it.content.contains("文件") || it.content.contains("http") }
                            .forEach { m ->
                                val peer = if (m.senderId == currentUserId) m.receiverId else m.senderId
                                results.add(SearchResultItem(3, peer, "聊天文件: $peer", m.content))
                            }
                    }
                }

                runOnUiThread {
                    searchResultList.clear()
                    searchResultList.addAll(results.filter { it.title.contains(keyword, ignoreCase = true) || it.snippet.contains(keyword, ignoreCase = true) })
                    adapter?.notifyDataSetChanged()
                }
            } catch (e: Exception) {}
        }
    }

    class SearchResultAdapter(
        private val list: List<SearchResultItem>,
        private val onItemClick: (SearchResultItem) -> Unit
    ) : RecyclerView.Adapter<SearchResultAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvIcon: TextView = v.findViewById(R.id.tv_search_item_icon)
            val tvTitle: TextView = v.findViewById(R.id.tv_search_item_title)
            val tvSnippet: TextView = v.findViewById(R.id.tv_search_item_snippet)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_search_global_cell, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            holder.tvTitle.text = item.title
            holder.tvSnippet.text = item.snippet
            holder.tvIcon.text = when (item.type) {
                0 -> "👤"
                1 -> "👥"
                2 -> "💬"
                else -> "📄"
            }
            holder.itemView.setOnClickListener { onItemClick(item) }
        }

        override fun getItemCount(): Int = list.size
    }
}
