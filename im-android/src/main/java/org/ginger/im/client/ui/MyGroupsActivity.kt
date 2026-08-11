package org.ginger.im.client.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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

/**
 * 微信 1:1 "我的群聊" 列表 Activity
 * 展现当前用户所加入的所有群聊卡片，右上角 ➕ 可直接发起群聊
 *
 * @author ginger
 */
class MyGroupsActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnCreateGroupPlus: TextView
    private lateinit var etSearch: EditText
    private lateinit var rvGroups: RecyclerView

    private var currentUserId: String = ""
    private val allGroupsList = mutableListOf<Map<String, Any>>()
    private val filteredGroupsList = mutableListOf<Map<String, Any>>()
    private var adapter: MyGroupsAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_groups)

        currentUserId = intent.getStringExtra("userId") ?: ImTcpClient.userId

        btnBack = findViewById(R.id.btn_my_groups_back)
        btnCreateGroupPlus = findViewById(R.id.btn_create_group_plus)
        etSearch = findViewById(R.id.et_search_my_groups)
        rvGroups = findViewById(R.id.rv_my_groups_list)

        btnBack.setOnClickListener { finish() }

        // 右上角 ➕ 创建群聊按钮
        btnCreateGroupPlus.setOnClickListener {
            val intent = Intent(this, SelectFriendsActivity::class.java).apply {
                putExtra("currentUserId", currentUserId)
                putExtra("mode", "CREATE_GROUP")
            }
            startActivity(intent)
        }

        rvGroups.layoutManager = LinearLayoutManager(this)
        adapter = MyGroupsAdapter(filteredGroupsList) { group ->
            val gId = group["groupId"]?.toString() ?: ""
            val gName = group["groupName"]?.toString() ?: gId
            val intent = Intent(this, ChatActivity::class.java).apply {
                putExtra("userId", currentUserId)
                putExtra("chatType", 1) // 1-群聊
                putExtra("targetId", gId)
                putExtra("title", gName)
            }
            startActivity(intent)
        }
        rvGroups.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterGroups(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    override fun onResume() {
        super.onResume()
        loadMyGroups()
    }

    private fun loadMyGroups() {
        ApiClient.getMyGroups(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                @Suppress("UNCHECKED_CAST")
                val groups = result["groups"] as? List<Map<String, Any>> ?: emptyList()
                runOnUiThread {
                    allGroupsList.clear()
                    allGroupsList.addAll(groups)
                    filterGroups(etSearch.text.toString())
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@MyGroupsActivity, "加载群聊列表失败: $errorMsg", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun filterGroups(query: String) {
        filteredGroupsList.clear()
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            filteredGroupsList.addAll(allGroupsList)
        } else {
            for (g in allGroupsList) {
                val gName = (g["groupName"]?.toString() ?: "").lowercase()
                val gId = (g["groupId"]?.toString() ?: "").lowercase()
                if (gName.contains(q) || gId.contains(q)) {
                    filteredGroupsList.add(g)
                }
            }
        }
        adapter?.notifyDataSetChanged()
    }

    class MyGroupsAdapter(
        private val list: List<Map<String, Any>>,
        private val onItemClick: (Map<String, Any>) -> Unit
    ) : RecyclerView.Adapter<MyGroupsAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvAvatar: TextView = v.findViewById(R.id.tv_group_avatar)
            val tvTitleCount: TextView = v.findViewById(R.id.tv_group_title_count)
            val tvAnnouncementSub: TextView = v.findViewById(R.id.tv_group_announcement_sub)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_my_group_cell, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            val gName = item["groupName"]?.toString() ?: "群聊"
            val mCount = (item["memberCount"] as? Number)?.toInt() ?: 1
            val ann = item["announcement"]?.toString() ?: "暂无群公告"

            holder.tvTitleCount.text = "$gName ($mCount)"
            holder.tvAnnouncementSub.text = "公告: $ann"
            holder.itemView.setOnClickListener { onItemClick(item) }
        }

        override fun getItemCount(): Int = list.size
    }
}
