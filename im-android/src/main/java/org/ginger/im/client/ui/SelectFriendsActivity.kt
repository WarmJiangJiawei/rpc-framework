package org.ginger.im.client.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient

/**
 * 微信 1:1 发起群聊与多选好友拉人入群 Activity
 *
 * @author ginger
 */
class SelectFriendsActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var tvTitle: TextView
    private lateinit var btnDone: TextView
    private lateinit var etSearch: EditText
    private lateinit var rvFriends: RecyclerView

    private var currentUserId: String = ""
    private var mode: String = "CREATE_GROUP" // CREATE_GROUP 或 INVITE_MEMBER
    private var groupId: String = ""
    private var existingMemberSet: Set<String> = emptySet()

    private val allFriendsList = mutableListOf<Map<String, Any>>()
    private val filteredFriendsList = mutableListOf<Map<String, Any>>()
    private val selectedUserIds = mutableSetOf<String>()
    private var adapter: SelectFriendsAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_select_friends)

        currentUserId = intent.getStringExtra("currentUserId") ?: ImTcpClient.userId
        mode = intent.getStringExtra("mode") ?: "CREATE_GROUP"
        groupId = intent.getStringExtra("groupId") ?: ""
        val existingList = intent.getStringArrayListExtra("existingMemberIds") ?: arrayListOf()
        existingMemberSet = existingList.toSet()

        btnBack = findViewById(R.id.btn_select_friends_back)
        tvTitle = findViewById(R.id.tv_select_friends_title)
        btnDone = findViewById(R.id.btn_select_friends_done)
        etSearch = findViewById(R.id.et_search_friend)
        rvFriends = findViewById(R.id.rv_friends_selectable)

        tvTitle.text = when (mode) {
            "INVITE_MEMBER" -> "添加群成员"
            "FORWARD" -> "选择转发目标"
            else -> "发起群聊"
        }
        btnBack.setOnClickListener { finish() }

        rvFriends.layoutManager = LinearLayoutManager(this)
        adapter = SelectFriendsAdapter(filteredFriendsList, selectedUserIds, existingMemberSet) {
            if (mode == "FORWARD") {
                val selectedId = selectedUserIds.firstOrNull()
                if (selectedId != null) {
                    val resIntent = Intent().apply {
                        putExtra("targetId", selectedId)
                    }
                    setResult(RESULT_OK, resIntent)
                    finish()
                }
            } else {
                updateDoneButton()
            }
        }
        rvFriends.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterFriends(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnDone.setOnClickListener {
            if (mode == "FORWARD") {
                val selectedId = selectedUserIds.firstOrNull()
                if (selectedId != null) {
                    val resIntent = Intent().apply {
                        putExtra("targetId", selectedId)
                    }
                    setResult(RESULT_OK, resIntent)
                    finish()
                } else {
                    Toast.makeText(this, "请选择要转发的联系人", Toast.LENGTH_SHORT).show()
                }
                return@setOnClickListener
            }

            val newlySelected = selectedUserIds.filter { !existingMemberSet.contains(it) }
            if (newlySelected.isEmpty()) {
                Toast.makeText(this, "请选择要添加的成员", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (mode == "INVITE_MEMBER") {
                performInviteMembers(newlySelected)
            } else {
                if (selectedUserIds.size < 2) {
                    Toast.makeText(this, "发起群聊至少需要选择 2 位好友 (含群主共 3 人以上)", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                showCreateGroupDialog()
            }
        }

        loadFriends()
    }

    private fun loadFriends() {
        ApiClient.getFriendList(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                @Suppress("UNCHECKED_CAST")
                val list = result["friends"] as? List<Map<String, Any>> ?: emptyList()
                runOnUiThread {
                    allFriendsList.clear()
                    allFriendsList.addAll(list)
                    filterFriends(etSearch.text.toString())
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@SelectFriendsActivity, "加载好友失败: $errorMsg", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun filterFriends(query: String) {
        filteredFriendsList.clear()
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            filteredFriendsList.addAll(allFriendsList)
        } else {
            for (f in allFriendsList) {
                val nickname = (f["nickname"]?.toString() ?: "").lowercase()
                val friendId = (f["userId"]?.toString() ?: f["friendId"]?.toString() ?: "").lowercase()
                if (nickname.contains(q) || friendId.contains(q)) {
                    filteredFriendsList.add(f)
                }
            }
        }
        adapter?.notifyDataSetChanged()
    }

    private fun updateDoneButton() {
        val newSelectedCount = selectedUserIds.count { !existingMemberSet.contains(it) }
        btnDone.text = "完成 (${newSelectedCount})"
    }

    private fun showCreateGroupDialog() {
        val etGroupName = EditText(this).apply {
            hint = "输入群聊名称 (留空按好友前3位昵称拼接)"
        }
        AlertDialog.Builder(this)
            .setTitle("💬 创建群聊")
            .setView(etGroupName)
            .setPositiveButton("创建并进入") { _, _ ->
                val inputName = etGroupName.text.toString().trim()
                val finalGroupName = if (inputName.isNotEmpty()) {
                    inputName
                } else {
                    val selNicks = allFriendsList.filter { selectedUserIds.contains(it["userId"]?.toString() ?: it["friendId"]?.toString()) }
                        .map { (it["nickname"]?.toString() ?: "").ifEmpty { it["userId"]?.toString() ?: "" } }
                        .take(3)
                    if (selNicks.isNotEmpty()) selNicks.joinToString("、") else "群聊"
                }
                performCreateGroup(finalGroupName)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun performCreateGroup(groupName: String) {
        Toast.makeText(this, "正在创建群聊...", Toast.LENGTH_SHORT).show()
        val memberList = selectedUserIds.toList()

        ApiClient.createGroup(AppConfig.baseUrl, currentUserId, groupName, memberList, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val newGroupId = result["groupId"]?.toString() ?: ""
                val newGroupName = result["groupName"]?.toString() ?: groupName

                // 写入 Room 本地数据库，使主界面消息会话列表实时呈现该群聊会话
                Thread {
                    try {
                        val db = org.ginger.im.client.db.AppLocalDatabase.getInstance(this@SelectFriendsActivity)
                        kotlinx.coroutines.runBlocking {
                            db.messageDao().insertMessage(
                                org.ginger.im.client.db.LocalMessageEntity(
                                    msgId = java.util.UUID.randomUUID().toString(),
                                    senderId = currentUserId,
                                    receiverId = newGroupId,
                                    content = "你创建并加入了群聊【$newGroupName】",
                                    chatType = 1,
                                    isSentByMe = true,
                                    status = 1,
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                        }
                    } catch (e: Exception) {}
                }.start()

                runOnUiThread {
                    Toast.makeText(this@SelectFriendsActivity, "群聊【$newGroupName】创建成功！", Toast.LENGTH_SHORT).show()
                    val intent = Intent(this@SelectFriendsActivity, ChatActivity::class.java).apply {
                        putExtra("userId", currentUserId)
                        putExtra("chatType", 1) // 1-群聊
                        putExtra("targetId", newGroupId)
                        putExtra("title", newGroupName)
                    }
                    startActivity(intent)
                    finish()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@SelectFriendsActivity, "创建失败: $errorMsg", Toast.LENGTH_LONG).show()
                }
            }
        })
    }

    private fun performInviteMembers(newlySelectedMembers: List<String>) {
        Toast.makeText(this, "正在添加群成员...", Toast.LENGTH_SHORT).show()

        ApiClient.addGroupMembers(AppConfig.baseUrl, groupId, currentUserId, newlySelectedMembers, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                runOnUiThread {
                    Toast.makeText(this@SelectFriendsActivity, "已添加选中的成员", Toast.LENGTH_SHORT).show()
                    setResult(RESULT_OK)
                    finish()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@SelectFriendsActivity, "添加失败: $errorMsg", Toast.LENGTH_LONG).show()
                }
            }
        })
    }

    class SelectFriendsAdapter(
        private val list: List<Map<String, Any>>,
        private val selectedSet: MutableSet<String>,
        private val existingSet: Set<String>,
        private val onItemCheckedChange: () -> Unit
    ) : RecyclerView.Adapter<SelectFriendsAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val checkBox: CheckBox = v.findViewById(R.id.cb_select_friend)
            val tvAvatar: TextView = v.findViewById(R.id.tv_friend_avatar)
            val tvNickname: TextView = v.findViewById(R.id.tv_friend_nickname)
            val tvAccount: TextView = v.findViewById(R.id.tv_friend_account)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_select_friend_checkable, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            val friendId = item["userId"]?.toString() ?: item["friendId"]?.toString() ?: ""
            val nickname = item["nickname"]?.toString() ?: friendId

            val isExisting = existingSet.contains(friendId)

            holder.tvNickname.text = nickname
            if (isExisting) {
                holder.tvAccount.text = "账号: $friendId (已在群聊中)"
                holder.checkBox.isChecked = true
                holder.checkBox.isEnabled = false
                holder.itemView.alpha = 0.5f
                holder.itemView.setOnClickListener(null)
            } else {
                holder.tvAccount.text = "账号: $friendId"
                holder.checkBox.isChecked = selectedSet.contains(friendId)
                holder.checkBox.isEnabled = true
                holder.itemView.alpha = 1.0f
                holder.itemView.setOnClickListener {
                    if (selectedSet.contains(friendId)) {
                        selectedSet.remove(friendId)
                        holder.checkBox.isChecked = false
                    } else {
                        selectedSet.add(friendId)
                        holder.checkBox.isChecked = true
                    }
                    onItemCheckedChange()
                }
            }
        }

        override fun getItemCount(): Int = list.size
    }
}
