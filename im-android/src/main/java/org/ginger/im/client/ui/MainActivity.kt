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
import android.view.WindowManager
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.db.AppLocalDatabase
import org.ginger.im.client.db.LocalMessageEntity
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
    private lateinit var viewDiscover: View
    private lateinit var viewMe: View

    // 内存维护会话与好友列表
    private val sessionList = mutableListOf<SessionModel>()
    private val friendList = mutableListOf<FriendModel>()

    private val profileLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        loadMyProfileInfo()
    }

    private fun loadMyProfileInfo() {
        ApiClient.getUserInfo(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val nick = result["nickname"]?.toString() ?: currentUserId
                runOnUiThread {
                    try {
                        val tvMeNickname = viewMe.findViewById<TextView>(R.id.tv_me_nickname)
                        tvMeNickname.text = nick
                    } catch (e: Exception) {}
                }
            }
            override fun onError(errorMsg: String) {}
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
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
                    tvConnectionIndicator.text = "● 在线"
                    tvConnectionIndicator.setTextColor(resources.getColor(R.color.online_green, theme))
                } else {
                    tvConnectionIndicator.text = "● 已断开"
                    tvConnectionIndicator.setTextColor(resources.getColor(R.color.offline_red, theme))
                }
            }
        }

        // 监听管理员强踢下线指令
        ImTcpClient.setOnKickoutListener { kickReason ->
            runOnUiThread {
                Toast.makeText(this, kickReason, Toast.LENGTH_LONG).show()
                val intent = Intent(this, LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    putExtra("kickReason", kickReason)
                }
                startActivity(intent)
                finish()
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
                        updateSessionList(targetId, latest.content, isUnread = false, timestamp = latest.timestamp)
                    }
                }
            }
        }

        initViews()

        // 顶部微信 1:1 快捷 + 菜单
        btnQuickAdd.setOnClickListener {
            val popup = PopupMenu(this, btnQuickAdd)
            popup.menu.add(0, 1, 0, "💬 发起群聊")
            popup.menu.add(0, 2, 1, "➕ 添加朋友")
            popup.menu.add(0, 3, 2, "📷 扫一扫")
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> {
                        val intent = Intent(this, SelectFriendsActivity::class.java).apply {
                            putExtra("currentUserId", currentUserId)
                            putExtra("mode", "CREATE_GROUP")
                        }
                        startActivity(intent)
                        true
                    }
                    2 -> {
                        showAddFriendDialog()
                        true
                    }
                    3 -> {
                        val intent = Intent(this, ScanQrCodeActivity::class.java).apply {
                            putExtra("userId", currentUserId)
                        }
                        startActivity(intent)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }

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
                R.id.nav_discover -> {
                    showTab(2)
                    true
                }
                R.id.nav_me -> {
                    showTab(3)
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

        // 1. 初始化永久置顶的 AI 智能小助手会话
        sessionList.add(SessionModel("user_ai_assistant", "🤖 Ginger AI 智能小助手", "你好！我是你的专属 AI 智能助理，随时为你解答技术问题与提炼总结 🚀", "刚刚", unreadCount = 0, isPinned = true))
        // 2. 初始化默认模拟测试会话
        sessionList.add(SessionModel("user_02", "Ginger系统测试机器人", "你好，即时通讯接入成功！", "17:05", unreadCount = 1))

        val sessionAdapter = SessionAdapter(sessionList,
            onClick = { session ->
                session.unreadCount = 0 // 点击进入后清除未读红点
                val isGroup = session.targetId.startsWith("group_") || session.targetId.startsWith("GROUP_") || groupCacheMap.containsKey(session.targetId)
                openChatWindow(session.targetId, isGroup = isGroup)
            },
            onLongClick = { session ->
                showSessionActionMenu(session)
            }
        )
        rvSessionList.adapter = sessionAdapter

        // 全局搜索框：同时过滤会话标题与 Room 本地全量聊天记录
        etSearchChats.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val keyword = s.toString().trim()
                if (keyword.isEmpty()) {
                    sortAndRefreshSessions()
                } else {
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        try {
                            val db = AppLocalDatabase.getInstance(this@MainActivity)
                            val matchedMsgs = db.messageDao().searchRawLocalMessages(keyword)
                            val matchedTargetIds = matchedMsgs.map { if (it.senderId == currentUserId) it.receiverId else it.senderId }.toSet()

                            val filtered = sessionList.filter {
                                it.title.contains(keyword, ignoreCase = true) ||
                                it.lastMessage.contains(keyword, ignoreCase = true) ||
                                matchedTargetIds.contains(it.targetId)
                            }
                            runOnUiThread {
                                sessionAdapter.updateData(filtered)
                            }
                        } catch (e: Exception) {
                            runOnUiThread {
                                val filtered = sessionList.filter {
                                    it.title.contains(keyword, ignoreCase = true) || it.lastMessage.contains(keyword, ignoreCase = true)
                                }
                                sessionAdapter.updateData(filtered)
                            }
                        }
                    }
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // ------------------ Tab 2: 通讯录与好友 ------------------
        viewContacts = inflater.inflate(R.layout.fragment_contacts, flContainer, false)
        val btnMomentsBar = viewContacts.findViewById<LinearLayout>(R.id.btn_moments_bar)
        val btnAddFriendBar = viewContacts.findViewById<LinearLayout>(R.id.btn_add_friend_bar)
        val btnGroupChatsBar = viewContacts.findViewById<LinearLayout>(R.id.btn_group_chats_bar)
        val rvFriendsList = viewContacts.findViewById<RecyclerView>(R.id.rv_friends_list)
        rvFriendsList.layoutManager = LinearLayoutManager(this)

        btnMomentsBar?.setOnClickListener {
            val intent = Intent(this, MomentsActivity::class.java).apply {
                putExtra("userId", currentUserId)
            }
            startActivity(intent)
        }
        btnAddFriendBar.setOnClickListener {
            val intent = Intent(this, NewFriendsActivity::class.java).apply {
                putExtra("userId", currentUserId)
            }
            startActivity(intent)
        }
        btnGroupChatsBar.setOnClickListener {
            val intent = Intent(this, MyGroupsActivity::class.java).apply {
                putExtra("userId", currentUserId)
            }
            startActivity(intent)
        }

        // ------------------ Tab 3: 发现 (朋友圈与扫一扫) ------------------
        viewDiscover = inflater.inflate(R.layout.fragment_discover, flContainer, false)
        try {
            val btnDiscoverMoments = viewDiscover.findViewById<View>(R.id.btn_discover_moments)
            btnDiscoverMoments?.setOnClickListener {
                startActivity(Intent(this, MomentsActivity::class.java).apply { putExtra("userId", currentUserId) })
            }
            val btnDiscoverScan = viewDiscover.findViewById<View>(R.id.btn_discover_scan)
            btnDiscoverScan?.setOnClickListener {
                startActivity(Intent(this, ScanQrCodeActivity::class.java).apply { putExtra("userId", currentUserId) })
            }
        } catch (e: Exception) {}

        // ------------------ Tab 4: 个人中心 ------------------
        viewMe = inflater.inflate(R.layout.fragment_me, flContainer, false)
        val cardMeProfile = viewMe.findViewById<View>(R.id.card_me_profile)
        val tvMeNickname = viewMe.findViewById<TextView>(R.id.tv_me_nickname)
        val tvMeUserId = viewMe.findViewById<TextView>(R.id.tv_me_user_id)
        val tvMeThemeTitle = viewMe.findViewById<TextView>(R.id.tv_me_theme_title)
        val btnThemeSetting = viewMe.findViewById<View>(R.id.btn_theme_setting)
        val btnLogout = viewMe.findViewById<Button>(R.id.btn_logout)

        try {
            val btnFileBox = viewMe.findViewById<View>(R.id.btn_file_box)
            btnFileBox?.setOnClickListener {
                startActivity(Intent(this, FileBoxActivity::class.java).apply { putExtra("currentUserId", currentUserId) })
            }
            val btnSystemNotice = viewMe.findViewById<View>(R.id.btn_system_notice)
            btnSystemNotice?.setOnClickListener {
                startActivity(Intent(this, SystemNoticeActivity::class.java).apply { putExtra("currentUserId", currentUserId) })
            }
            val btnStickerStore = viewMe.findViewById<View>(R.id.btn_sticker_store)
            btnStickerStore?.setOnClickListener {
                startActivity(Intent(this, StickerStoreActivity::class.java).apply { putExtra("currentUserId", currentUserId) })
            }
            val btnSettings = viewMe.findViewById<View>(R.id.btn_settings)
            btnSettings?.setOnClickListener {
                startActivity(Intent(this, SettingsActivity::class.java).apply { putExtra("currentUserId", currentUserId) })
            }
        } catch (e: Exception) {}

        tvMeNickname.text = "IM 用户 ($currentUserId)"
        tvMeUserId.text = "账号: $currentUserId"

        cardMeProfile.setOnClickListener {
            val intent = Intent(this, MyProfileActivity::class.java).apply {
                putExtra("userId", currentUserId)
            }
            profileLauncher.launch(intent)
        }
        loadMyProfileInfo()

        val currentMode = org.ginger.im.client.util.ThemeManager.getCurrentMode(this)
        tvMeThemeTitle.text = org.ginger.im.client.util.ThemeManager.getModeTitle(currentMode)

        btnThemeSetting.setOnClickListener {
            showThemeChoiceDialog(tvMeThemeTitle)
        }

        btnLogout.setOnClickListener {
            ImTcpClient.disconnect("User logout")
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private fun showThemeChoiceDialog(tvThemeTitle: TextView) {
        val themes = arrayOf(
            "🌓 跟随系统 (推荐，与 Android/iOS 系统自动同步)",
            "☀️ 清爽明亮 (浅色模式)",
            "🌙 曜石暗黑 (深色模式)"
        )
        val currentMode = org.ginger.im.client.util.ThemeManager.getCurrentMode(this)

        AlertDialog.Builder(this)
            .setTitle("🎨 选择外观主题模式")
            .setSingleChoiceItems(themes, currentMode) { dialog, which ->
                org.ginger.im.client.util.ThemeManager.setThemeMode(this, which)
                tvThemeTitle.text = org.ginger.im.client.util.ThemeManager.getModeTitle(which)
                dialog.dismiss()
                recreate() // 重建 Activity 以立即加载全新主题属性
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showTab(index: Int) {
        flContainer.removeAllViews()
        when (index) {
            0 -> {
                tvMainTitle.text = "Ginger IM (消息)"
                btnQuickAdd.visibility = View.VISIBLE
                flContainer.addView(viewChats)
            }
            1 -> {
                tvMainTitle.text = "通讯录"
                btnQuickAdd.visibility = View.VISIBLE
                flContainer.addView(viewContacts)
                fetchFriendList()
            }
            2 -> {
                tvMainTitle.text = "发现"
                btnQuickAdd.visibility = View.GONE
                flContainer.addView(viewDiscover)
            }
            3 -> {
                tvMainTitle.text = "我"
                btnQuickAdd.visibility = View.GONE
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
                        val applyMsg = greeting.ifEmpty { "你好，我是 $currentUserId，请求添加好友" }
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            try {
                                val db = org.ginger.im.client.db.AppLocalDatabase.getInstance(this@MainActivity)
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

    // 弹出微信 1:1 风格好友多选建群对话框
    private fun showCreateGroupDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_create_group, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnClose = dialogView.findViewById<TextView>(R.id.btn_close_group_dialog)
        val etGroupName = dialogView.findViewById<EditText>(R.id.et_dialog_group_name)
        val tvSelectCountTip = dialogView.findViewById<TextView>(R.id.tv_select_count_tip)
        val rvSelectFriends = dialogView.findViewById<RecyclerView>(R.id.rv_dialog_select_friends)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_dialog_group_cancel)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btn_dialog_group_confirm)

        val selectedMembers = mutableListOf<String>()

        rvSelectFriends.layoutManager = LinearLayoutManager(this)
        rvSelectFriends.adapter = SelectFriendAdapter(friendListCache) { selectedList ->
            selectedMembers.clear()
            selectedMembers.addAll(selectedList)
            tvSelectCountTip.text = "已选择 ${selectedMembers.size} 人"
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            val groupName = etGroupName.text.toString().trim()
            if (selectedMembers.size < 2) {
                Toast.makeText(this, "发起群聊至少需要选择 2 位好友 (含群主共 3 人以上)", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val autoGroupId = "group_" + System.currentTimeMillis()
            val memberList = selectedMembers.toList()

            ApiClient.createGroup(AppConfig.baseUrl, autoGroupId, groupName, currentUserId, memberList, object : ApiClient.ApiCallback<Map<String, Any>> {
                override fun onSuccess(result: Map<String, Any>) {
                    val finalGroupId = result["groupId"]?.toString() ?: autoGroupId
                    val finalGroupName = result["groupName"]?.toString() ?: groupName.ifEmpty { "群聊" }

                    // 写入系统通知消息进本地 Room 数据库
                    val memberNames = friendListCache.filter { memberList.contains(it.userId) }.map { it.nickname.ifEmpty { it.userId } }
                    val invitedStr = if (memberNames.isNotEmpty()) memberNames.joinToString("、") else "新成员"
                    val noticeText = "你邀请了 \"$invitedStr\" 加入了群聊"

                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        try {
                            val db = AppLocalDatabase.getInstance(this@MainActivity)
                            db.messageDao().insertMessage(
                                LocalMessageEntity(
                                    msgId = java.util.UUID.randomUUID().toString(),
                                    senderId = currentUserId,
                                    receiverId = finalGroupId,
                                    content = noticeText,
                                    chatType = 1,
                                    isSentByMe = true,
                                    status = 1
                                )
                            )
                        } catch (e: Exception) {}
                    }

                    groupCacheMap[finalGroupId] = finalGroupName

                    runOnUiThread {
                        updateSessionList(finalGroupId, noticeText, isUnread = false)
                        Toast.makeText(this@MainActivity, "群聊【$finalGroupName】创建成功！", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                        openChatWindow(finalGroupId, isGroup = true)
                    }
                }

                override fun onError(errorMsg: String) {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "建群失败: $errorMsg", Toast.LENGTH_SHORT).show()
                    }
                }
            })
        }

        dialog.show()
    }

    class SelectFriendAdapter(
        private val list: List<FriendModel>,
        private val onSelectionChanged: (List<String>) -> Unit
    ) : RecyclerView.Adapter<SelectFriendAdapter.ViewHolder>() {

        private val selectedSet = mutableSetOf<String>()

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvAvatar: TextView = v.findViewById(R.id.tv_select_friend_avatar)
            val tvName: TextView = v.findViewById(R.id.tv_select_friend_name)
            val tvId: TextView = v.findViewById(R.id.tv_select_friend_id)
            val cbSelect: CheckBox = v.findViewById(R.id.cb_select_friend)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_select_friend, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            holder.tvName.text = item.nickname.ifEmpty { item.userId }
            holder.tvId.text = "账号: ${item.userId}"
            holder.cbSelect.isChecked = selectedSet.contains(item.userId)

            holder.itemView.setOnClickListener {
                if (selectedSet.contains(item.userId)) {
                    selectedSet.remove(item.userId)
                } else {
                    selectedSet.add(item.userId)
                }
                holder.cbSelect.isChecked = selectedSet.contains(item.userId)
                onSelectionChanged(selectedSet.toList())
            }
        }

        override fun getItemCount(): Int = list.size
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
    private val groupCacheMap = java.util.concurrent.ConcurrentHashMap<String, String>()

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

        // 3. 加载用户加入的所有群聊会话与名称
        ApiClient.getMyGroups(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                @Suppress("UNCHECKED_CAST")
                val groups = result["groups"] as? List<Map<String, Any>> ?: emptyList()
                for (g in groups) {
                    val gId = g["groupId"]?.toString() ?: ""
                    val gName = g["groupName"]?.toString() ?: ""
                    if (gId.isNotEmpty() && gName.isNotEmpty()) {
                        groupCacheMap[gId] = gName
                        updateSessionList(gId, "群聊已开启", isUnread = false)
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

    private fun formatWeChatTime(timestamp: Long): String {
        if (timestamp <= 0) return "刚刚"
        val now = System.currentTimeMillis()
        val diff = now - timestamp
        
        val msgCal = java.util.Calendar.getInstance().apply { timeInMillis = timestamp }
        val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = now }

        val msgDay = msgCal.get(java.util.Calendar.DAY_OF_YEAR)
        val msgYear = msgCal.get(java.util.Calendar.YEAR)
        val nowDay = nowCal.get(java.util.Calendar.DAY_OF_YEAR)
        val nowYear = nowCal.get(java.util.Calendar.YEAR)

        return when {
            msgYear == nowYear && msgDay == nowDay -> {
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
            }
            msgYear == nowYear && nowDay - msgDay == 1 -> {
                "昨天 " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
            }
            msgYear == nowYear -> {
                java.text.SimpleDateFormat("M月d日", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
            }
            else -> {
                java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
            }
        }
    }

    private fun updateSessionList(targetId: String, content: String, isUnread: Boolean, timestamp: Long = System.currentTimeMillis()) {
        if (targetId.isEmpty() || targetId == currentUserId || isUuid(targetId)) return
        val isGroup = targetId.startsWith("group_") || targetId.startsWith("GROUP_") || groupCacheMap.containsKey(targetId)
        val timeDisplay = formatWeChatTime(timestamp)

        runOnUiThread {
            var session = sessionList.find { it.targetId == targetId }
            if (session != null) {
                sessionList.remove(session)
                session.lastMessage = content
                session.lastTime = timeDisplay
                if (isUnread) session.unreadCount += 1
                sessionList.add(0, session)
            } else {
                val friend = if (!isGroup) friendListCache.find { it.userId == targetId } else null
                val initialTitle = if (isGroup) (groupCacheMap[targetId] ?: "群聊") else (friend?.nickname?.takeIf { it.isNotEmpty() } ?: targetId)
                val newSession = SessionModel(targetId, initialTitle, content, timeDisplay, if (isUnread) 1 else 0)
                sessionList.add(0, newSession)

                if (isGroup) {
                    // 若为群聊，实时拉取最新的真实群名称
                    ApiClient.getGroupDetail(AppConfig.baseUrl, targetId, object : ApiClient.ApiCallback<Map<String, Any>> {
                        override fun onSuccess(result: Map<String, Any>) {
                            val gName = result["groupName"]?.toString() ?: ""
                            if (gName.isNotEmpty()) {
                                groupCacheMap[targetId] = gName
                                runOnUiThread {
                                    val item = sessionList.find { it.targetId == targetId }
                                    if (item != null) {
                                        item.title = gName
                                        val rvSessionList = viewChats.findViewById<RecyclerView>(R.id.rv_session_list)
                                        rvSessionList.adapter?.notifyDataSetChanged()
                                    }
                                }
                            }
                        }
                        override fun onError(errorMsg: String) {}
                    })
                } else {
                    // 若为单聊好友，实时请求服务器获取真实注册用户名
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
            }
            val rvSessionList = viewChats.findViewById<RecyclerView>(R.id.rv_session_list)
            rvSessionList.adapter?.notifyDataSetChanged()
        }
    }

    private fun updateAllSessionTitles() {
        runOnUiThread {
            for (session in sessionList) {
                val isGroup = session.targetId.startsWith("group_") || session.targetId.startsWith("GROUP_") || groupCacheMap.containsKey(session.targetId)
                if (isGroup) {
                    val gName = groupCacheMap[session.targetId]
                    if (gName != null && gName.isNotEmpty()) {
                        session.title = gName
                    }
                } else {
                    val friend = friendListCache.find { it.userId == session.targetId }
                    if (friend != null && friend.nickname.isNotEmpty()) {
                        session.title = friend.nickname
                    }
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
        val isGroupSession = isGroup || targetId.startsWith("group_") || targetId.startsWith("GROUP_") || groupCacheMap.containsKey(targetId)
        val friend = if (!isGroupSession) friendListCache.find { it.userId == targetId } else null
        val rawTitle = if (isGroupSession) (groupCacheMap[targetId] ?: "群聊") else (friend?.nickname?.takeIf { it.isNotEmpty() } ?: targetId)
        val cleanTitle = formatDisplayName(rawTitle)
        val intent = Intent(this, ChatActivity::class.java).apply {
            putExtra("userId", currentUserId)
            putExtra("targetId", targetId)
            putExtra("isGroup", isGroupSession)
            putExtra("chatType", if (isGroupSession) 1 else 0)
            putExtra("title", cleanTitle)
        }
        startActivity(intent)
    }

    private fun showSessionActionMenu(session: SessionModel) {
        val pinTitle = if (session.isPinned) "📌 取消置顶" else "📌 置顶会话"
        val muteTitle = if (session.isMuted) "🔔 允许通知" else "🔕 消息免打扰"
        val options = arrayOf(pinTitle, muteTitle, "🗑️ 删除会话")

        AlertDialog.Builder(this)
            .setTitle(session.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        session.isPinned = !session.isPinned
                        sortAndRefreshSessions()
                        Toast.makeText(this, if (session.isPinned) "已置顶" else "已取消置顶", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        session.isMuted = !session.isMuted
                        sortAndRefreshSessions()
                        Toast.makeText(this, if (session.isMuted) "已设为免打扰" else "已恢复允许通知", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        sessionList.remove(session)
                        sortAndRefreshSessions()
                        Toast.makeText(this, "会话已删除", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun sortAndRefreshSessions() {
        runOnUiThread {
            sessionList.sortWith(Comparator { s1, s2 ->
                when {
                    s1.isPinned && !s2.isPinned -> -1
                    !s1.isPinned && s2.isPinned -> 1
                    else -> 0
                }
            })
            val rvSessionList = viewChats.findViewById<RecyclerView>(R.id.rv_session_list)
            (rvSessionList.adapter as? SessionAdapter)?.updateData(sessionList.toList())
        }
    }

    // ------------------ 数据模型与 Adapter ------------------

    data class SessionModel(
        val targetId: String,
        var title: String,
        var lastMessage: String,
        var lastTime: String,
        var unreadCount: Int = 0,
        var isPinned: Boolean = false,
        var isMuted: Boolean = false
    )

    data class FriendModel(
        val userId: String,
        val nickname: String,
        val avatar: String
    )

    class SessionAdapter(
        private var items: List<SessionModel>,
        private val onClick: (SessionModel) -> Unit,
        private val onLongClick: (SessionModel) -> Unit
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
            val displayTitle = (if (item.isPinned) "📌 " else "") + item.title + (if (item.isMuted) " 🔕" else "")
            holder.tvTitle.text = displayTitle
            holder.tvLastMsg.text = item.lastMessage
            holder.tvLastTime.text = item.lastTime

            if (item.unreadCount > 0 && !item.isMuted) {
                holder.tvUnreadBadge.visibility = View.VISIBLE
                holder.tvUnreadBadge.text = item.unreadCount.toString()
            } else {
                holder.tvUnreadBadge.visibility = View.GONE
            }

            holder.itemView.setOnClickListener { onClick(item) }
            holder.itemView.setOnLongClickListener {
                onLongClick(item)
                true
            }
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
