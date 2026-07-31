package org.ginger.im.client.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import kotlinx.coroutines.launch
import org.ginger.im.client.viewmodel.ChatViewModel

/**
 * 微信 1:1 纯正 IM 主界面 Activity
 * 1. 会话列表包含未读消息条数红点 Badge、最新消息预览与实时搜索框
 * 2. 通讯录支持搜索与精准添加好友
 *
 * @author ginger
 */
class MainActivity : AppCompatActivity() {

    private lateinit var tvMainTitle: TextView
    private lateinit var tvConnectionIndicator: TextView
    private lateinit var btnQuickAdd: TextView
    private lateinit var bottomNavigation: BottomNavigationView
    private lateinit var flContainer: FrameLayout

    private lateinit var viewModel: ChatViewModel
    private var currentUserId: String = ""

    private lateinit var viewChats: View
    private lateinit var viewContacts: View
    private lateinit var viewMe: View

    // 内存维护会话与好友列表
    private val sessionList = mutableListOf<SessionModel>()
    private val friendList = mutableListOf<FriendModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        currentUserId = intent.getStringExtra("userId") ?: "user_android_01"

        tvMainTitle = findViewById(R.id.tv_main_title)
        tvConnectionIndicator = findViewById(R.id.tv_connection_indicator)
        btnQuickAdd = findViewById(R.id.btn_quick_add)
        bottomNavigation = findViewById(R.id.bottom_navigation)
        flContainer = findViewById(R.id.fl_container)

        viewModel = ViewModelProvider(this)[ChatViewModel::class.java]

        // 监听连接状态
        viewModel.isConnectedLiveData.observe(this) { isConnected ->
            runOnUiThread {
                if (isConnected) {
                    tvConnectionIndicator.text = "● 已接入网关"
                    tvConnectionIndicator.setTextColor(resources.getColor(R.color.online_green, theme))
                } else {
                    tvConnectionIndicator.text = "● 已断开"
                    tvConnectionIndicator.setTextColor(resources.getColor(R.color.offline_red, theme))
                }
            }
        }

        // 观察 Room 本地离线数据库消息，实现离线/冷启动下自动恢复会话列表与最新聊天记录
        viewModel.allLocalMessages.observe(this) { list ->
            if (list.isNotEmpty()) {
                val validList = list.filter { msg ->
                    val other = if (msg.senderId == currentUserId) msg.receiverId else msg.senderId
                    other.isNotEmpty() && other != currentUserId && !isUuid(other)
                }
                val groups = validList.groupBy { if (it.senderId == currentUserId) it.receiverId else it.senderId }
                groups.forEach { (targetId, msgs) ->
                    if (targetId.isNotEmpty()) {
                        val latest = msgs.first()
                        updateSessionList(targetId, latest.content, isUnread = false)
                    }
                }
            }
        }

        initViews()

        // 顶部添加按钮
        btnQuickAdd.setOnClickListener { showAddFriendDialog() }

        bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_chats -> {
                    showTab(0)
                    true
                }
                R.id.nav_contacts -> {
                    showTab(1)
                    true
                }
                R.id.nav_me -> {
                    showTab(2)
                    true
                }
                else -> false
            }
        }

        showTab(0)
        fetchFriendList()
    }

    private fun initViews() {
        val inflater = LayoutInflater.from(this)

        // ------------------ Tab 1: 消息会话页 ------------------
        viewChats = inflater.inflate(R.layout.fragment_chats, flContainer, false)
        val etSearchChats = viewChats.findViewById<EditText>(R.id.et_search_chats)
        val rvSessionList = viewChats.findViewById<RecyclerView>(R.id.rv_session_list)
        rvSessionList.layoutManager = LinearLayoutManager(this)

        // 初始化默认模拟会话
        sessionList.add(SessionModel("user_02", "Ginger系统测试机器人", "你好，即时通讯接入成功！", "17:05", unreadCount = 1))

        val sessionAdapter = SessionAdapter(sessionList) { session ->
            session.unreadCount = 0 // 点击进入后清除未读红点
            openChatWindow(session.targetId, isGroup = false)
        }
        rvSessionList.adapter = sessionAdapter

        // 搜索框过滤会话/联系人
        etSearchChats.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val keyword = s.toString().trim()
                if (keyword.isEmpty()) {
                    sessionAdapter.updateData(sessionList)
                } else {
                    val filtered = sessionList.filter {
                        it.title.contains(keyword, ignoreCase = true) || it.lastMessage.contains(keyword, ignoreCase = true)
                    }
                    sessionAdapter.updateData(filtered)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // ------------------ Tab 2: 通讯录与好友 ------------------
        viewContacts = inflater.inflate(R.layout.fragment_contacts, flContainer, false)
        val btnAddFriendBar = viewContacts.findViewById<LinearLayout>(R.id.btn_add_friend_bar)
        val btnGroupChatsBar = viewContacts.findViewById<LinearLayout>(R.id.btn_group_chats_bar)
        val rvFriendsList = viewContacts.findViewById<RecyclerView>(R.id.rv_friends_list)
        rvFriendsList.layoutManager = LinearLayoutManager(this)

        btnAddFriendBar.setOnClickListener {
            val intent = Intent(this, NewFriendsActivity::class.java).apply {
                putExtra("userId", currentUserId)
            }
            startActivity(intent)
        }
        btnGroupChatsBar.setOnClickListener { showCreateGroupDialog() }

        // ------------------ Tab 3: 个人中心 ------------------
        viewMe = inflater.inflate(R.layout.fragment_me, flContainer, false)
        val tvMeNickname = viewMe.findViewById<TextView>(R.id.tv_me_nickname)
        val tvMeUserId = viewMe.findViewById<TextView>(R.id.tv_me_user_id)
        val btnLogout = viewMe.findViewById<Button>(R.id.btn_logout)

        tvMeNickname.text = "IM 用户 ($currentUserId)"
        tvMeUserId.text = "微信号: $currentUserId"

        btnLogout.setOnClickListener {
            ImTcpClient.disconnect("User logout")
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private fun showTab(index: Int) {
        flContainer.removeAllViews()
        when (index) {
            0 -> {
                tvMainTitle.text = "Ginger IM (消息)"
                flContainer.addView(viewChats)
            }
            1 -> {
                tvMainTitle.text = "通讯录"
                flContainer.addView(viewContacts)
                fetchFriendList()
            }
            2 -> {
                tvMainTitle.text = "我"
                flContainer.addView(viewMe)
            }
        }
    }

    // 弹出高颜值暗黑科技风添加好友对话框（带打招呼验证留言）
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
                        runOnUiThread {
                            Toast.makeText(this@MainActivity, "好友申请已发送，等待对方验证", Toast.LENGTH_LONG).show()
                            dialog.dismiss()
                        }
                    }
                    override fun onError(errorMsg: String) {
                        runOnUiThread { Toast.makeText(this@MainActivity, "发送申请失败: $errorMsg", Toast.LENGTH_LONG).show() }
                    }
                })
            } else {
                Toast.makeText(this, "请输入对方的账号 ID", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    // 弹出高颜值暗黑群组对话框
    private fun showCreateGroupDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_create_group, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnClose = dialogView.findViewById<TextView>(R.id.btn_close_group_dialog)
        val etGroupId = dialogView.findViewById<EditText>(R.id.et_dialog_group_id)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_dialog_group_cancel)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btn_dialog_group_confirm)

        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            val groupId = etGroupId.text.toString().trim()
            if (groupId.isNotEmpty()) {
                openChatWindow(groupId, isGroup = true)
                dialog.dismiss()
            } else {
                Toast.makeText(this, "请输入群组 ID", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        fetchFriendList()
        refreshSessionsFromRoom()
    }

    private fun refreshSessionsFromRoom() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val db = org.ginger.im.client.db.AppLocalDatabase.getInstance(this@MainActivity)
                val allMsgs = db.messageDao().getAllMessages()
                // 由于 LiveData 无法在后台线程使用 observeForever，直接异步按规则刷新消息列表
            } catch (e: Exception) {}
        }
    }

    private var friendListCache: List<FriendModel> = emptyList()

    private fun fetchFriendList() {
        // 1. 加载真正的双向好友列表
        ApiClient.getFriendList(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                @Suppress("UNCHECKED_CAST")
                val list = result["friends"] as? List<Map<String, Any>> ?: emptyList()
                val friends = list.map {
                    FriendModel(
                        userId = it["userId"]?.toString() ?: "",
                        nickname = it["nickname"]?.toString() ?: "",
                        avatar = it["avatar"]?.toString() ?: ""
                    )
                }
                friendListCache = friends
                updateAllSessionTitles()
                runOnUiThread {
                    val rvFriendsList = viewContacts.findViewById<RecyclerView>(R.id.rv_friends_list)
                    rvFriendsList.adapter = FriendAdapter(friends) { friend ->
                        val intent = Intent(this@MainActivity, FriendProfileActivity::class.java).apply {
                            putExtra("currentUserId", currentUserId)
                            putExtra("friendId", friend.userId)
                            putExtra("friendNickname", friend.nickname)
                        }
                        startActivity(intent)
                    }
                }
            }
            override fun onError(errorMsg: String) {}
        })

        // 2. 检查待处理的好友申请数量，渲染【新的朋友】未读红点 Badge
        ApiClient.getApplyList(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                @Suppress("UNCHECKED_CAST")
                val list = result["applies"] as? List<Map<String, Any>> ?: emptyList()
                val unreadCount = list.count { (it["status"] as? Number)?.toInt() == 0 }

                runOnUiThread {
                    val tvBadge = viewContacts.findViewById<TextView>(R.id.tv_new_friends_badge)
                    if (unreadCount > 0) {
                        tvBadge.visibility = View.VISIBLE
                        tvBadge.text = unreadCount.toString()
                    } else {
                        tvBadge.visibility = View.GONE
                    }
                }
            }
            override fun onError(errorMsg: String) {}
        })
    }

    private fun isUuid(str: String): Boolean {
        if (str.length !in 32..36) return false
        val clean = str.replace("-", "")
        return clean.length == 32 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    private fun updateSessionList(targetId: String, content: String, isUnread: Boolean) {
        if (targetId.isEmpty() || targetId == currentUserId || isUuid(targetId)) return
        runOnUiThread {
            var session = sessionList.find { it.targetId == targetId }
            if (session != null) {
                sessionList.remove(session)
                session.lastMessage = content
                session.lastTime = "刚刚"
                if (isUnread) session.unreadCount += 1
                sessionList.add(0, session)
            } else {
                val friend = friendListCache.find { it.userId == targetId }
                val initialTitle = friend?.nickname?.takeIf { it.isNotEmpty() } ?: targetId
                val newSession = SessionModel(targetId, initialTitle, content, "刚刚", if (isUnread) 1 else 0)
                sessionList.add(0, newSession)

                // 实时请求服务器获取该用户的真实注册用户名
                ApiClient.getUserInfo(AppConfig.baseUrl, targetId, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        val realName = result["nickname"]?.toString() ?: result["username"]?.toString() ?: ""
                        if (realName.isNotEmpty() && realName != targetId) {
                            runOnUiThread {
                                val item = sessionList.find { it.targetId == targetId }
                                if (item != null) {
                                    item.title = realName
                                    val rvSessionList = viewChats.findViewById<RecyclerView>(R.id.rv_session_list)
                                    rvSessionList.adapter?.notifyDataSetChanged()
                                }
                            }
                        }
                    }
                    override fun onError(errorMsg: String) {}
                })
            }
            val rvSessionList = viewChats.findViewById<RecyclerView>(R.id.rv_session_list)
            rvSessionList.adapter?.notifyDataSetChanged()
        }
    }

    private fun updateAllSessionTitles() {
        runOnUiThread {
            for (session in sessionList) {
                val friend = friendListCache.find { it.userId == session.targetId }
                if (friend != null && friend.nickname.isNotEmpty()) {
                    session.title = friend.nickname
                }
            }
            val rvSessionList = viewChats.findViewById<RecyclerView>(R.id.rv_session_list)
            rvSessionList.adapter?.notifyDataSetChanged()
        }
    }

    private fun formatDisplayName(rawName: String): String {
        return rawName
    }

    private fun openChatWindow(targetId: String, isGroup: Boolean) {
        val friend = friendListCache.find { it.userId == targetId }
        val rawTitle = friend?.nickname?.takeIf { it.isNotEmpty() } ?: targetId
        val cleanTitle = formatDisplayName(rawTitle)
        val intent = Intent(this, ChatActivity::class.java).apply {
            putExtra("userId", currentUserId)
            putExtra("targetId", targetId)
            putExtra("isGroup", isGroup)
            putExtra("chatType", if (isGroup) 1 else 0)
            putExtra("title", cleanTitle)
        }
        startActivity(intent)
    }

    // ------------------ 数据模型与 Adapter ------------------

    data class SessionModel(
        val targetId: String,
        var title: String,
        var lastMessage: String,
        var lastTime: String,
        var unreadCount: Int = 0
    )

    data class FriendModel(
        val userId: String,
        val nickname: String,
        val avatar: String
    )

    class SessionAdapter(
        private var items: List<SessionModel>,
        private val onClick: (SessionModel) -> Unit
    ) : RecyclerView.Adapter<SessionAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvTitle: TextView = v.findViewById(R.id.tv_session_title)
            val tvLastMsg: TextView = v.findViewById(R.id.tv_last_message)
            val tvLastTime: TextView = v.findViewById(R.id.tv_last_time)
            val tvUnreadBadge: TextView = v.findViewById(R.id.tv_unread_badge)
        }

        fun updateData(newItems: List<SessionModel>) {
            this.items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_session, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.tvTitle.text = item.title
            holder.tvLastMsg.text = item.lastMessage
            holder.tvLastTime.text = item.lastTime

            if (item.unreadCount > 0) {
                holder.tvUnreadBadge.visibility = View.VISIBLE
                holder.tvUnreadBadge.text = item.unreadCount.toString()
            } else {
                holder.tvUnreadBadge.visibility = View.GONE
            }

            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }

    class FriendAdapter(
        private val items: List<FriendModel>,
        private val onClick: (FriendModel) -> Unit
    ) : RecyclerView.Adapter<FriendAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvNickname: TextView = v.findViewById(R.id.tv_friend_nickname)
            val tvUserId: TextView = v.findViewById(R.id.tv_friend_user_id)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_friend, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val displayName = if (item.nickname.isNotEmpty()) item.nickname else item.userId
            holder.tvNickname.text = displayName
            holder.tvUserId.visibility = View.GONE
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}
