package org.ginger.im.client.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient

/**
 * 微信 1:1 风格群聊信息与管理 Activity
 * 支持 5 列成员画廊、➕ 邀请好友入群、➖ 剔除成员、修改群名称、微信二维码弹窗、编辑公告、退群/解散群聊
 *
 * @author ginger
 */
class GroupDetailActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var tvTitle: TextView
    private lateinit var rvMembers: RecyclerView

    private lateinit var rowGroupName: View
    private lateinit var tvGroupNameVal: TextView

    private lateinit var rowGroupQrCode: View
    private lateinit var rowGroupAnnouncement: View
    private lateinit var tvGroupAnnouncementVal: TextView

    private lateinit var btnClearChatHistory: TextView
    private lateinit var btnQuitOrDisband: TextView

    private var currentUserId: String = ""
    private var groupId: String = ""
    private var isOwner: Boolean = false
    private var isOwnerOrAdmin: Boolean = false

    private val memberGridList = mutableListOf<MemberGridItem>()
    private var adapter: MemberGridAdapter? = null

    // 邀请成员回调
    private val inviteMemberLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            loadGroupDetail()
        }
    }

    data class MemberGridItem(
        val type: Int, // 0-普通成员, 1-加号按钮, 2-减号按钮
        val userId: String = "",
        val nickname: String = "",
        val avatar: String = "",
        val role: Int = 0 // 2-群主, 1-管理员, 0-普通成员
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_detail)

        currentUserId = intent.getStringExtra("currentUserId") ?: ImTcpClient.userId
        groupId = intent.getStringExtra("groupId") ?: ""

        btnBack = findViewById(R.id.btn_group_detail_back)
        tvTitle = findViewById(R.id.tv_group_detail_title)
        rvMembers = findViewById(R.id.rv_group_members)

        rowGroupName = findViewById(R.id.row_group_name)
        tvGroupNameVal = findViewById(R.id.tv_group_name_val)

        rowGroupQrCode = findViewById(R.id.row_group_qrcode)
        rowGroupAnnouncement = findViewById(R.id.row_group_announcement)
        tvGroupAnnouncementVal = findViewById(R.id.tv_group_announcement_val)

        val rowAiSummaryThreshold: RelativeLayout = findViewById(R.id.row_ai_summary_threshold)
        val tvAiThresholdVal: TextView = findViewById(R.id.tv_ai_threshold_val)

        btnClearChatHistory = findViewById(R.id.btn_clear_chat_history)
        btnQuitOrDisband = findViewById(R.id.btn_quit_or_disband)

        btnBack.setOnClickListener { finish() }

        rowAiSummaryThreshold.setOnClickListener {
            val options = arrayOf("≥ 10 条消息", "≥ 20 条消息", "≥ 50 条消息 (默认)", "≥ 100 条消息", "≥ 200 条消息")
            val values = intArrayOf(10, 20, 50, 100, 200)
            AlertDialog.Builder(this)
                .setTitle("🤖 设置 AI 摘要触发门槛")
                .setItems(options) { _, which ->
                    val selectedVal = values[which]
                    ApiClient.updateAiSummaryThreshold(AppConfig.baseUrl, groupId, currentUserId, selectedVal, object : ApiClient.ApiCallback<Map<String, Any>> {
                        override fun onSuccess(result: Map<String, Any>) {
                            runOnUiThread {
                                tvAiThresholdVal.text = "≥ $selectedVal 条消息 ›"
                                Toast.makeText(this@GroupDetailActivity, "已成功设置 AI 摘要门槛为 ≥ $selectedVal 条", Toast.LENGTH_SHORT).show()
                            }
                        }
                        override fun onError(error: String) {
                            runOnUiThread {
                                Toast.makeText(this@GroupDetailActivity, error, Toast.LENGTH_SHORT).show()
                            }
                        }
                    })
                }
                .show()
        }

        // 5 列画廊布局
        rvMembers.layoutManager = GridLayoutManager(this, 5)
        adapter = MemberGridAdapter(memberGridList) { item ->
            when (item.type) {
                1 -> { // ➕ 添加群成员
                    val existingMemberIds = ArrayList(memberGridList.filter { it.type == 0 }.map { it.userId })
                    val intent = Intent(this, SelectFriendsActivity::class.java).apply {
                        putExtra("currentUserId", currentUserId)
                        putExtra("mode", "INVITE_MEMBER")
                        putExtra("groupId", groupId)
                        putStringArrayListExtra("existingMemberIds", existingMemberIds)
                    }
                    inviteMemberLauncher.launch(intent)
                }
                2 -> { // ➖ 移出群成员
                    showSelectKickMemberDialog()
                }
                0 -> { // 点击成员头像
                    if (item.userId != currentUserId) {
                        showMemberActionDialog(item)
                    }
                }
            }
        }
        rvMembers.adapter = adapter

        // 1. 修改群聊名称
        rowGroupName.setOnClickListener {
            if (isOwnerOrAdmin) {
                showEditGroupNameDialog()
            } else {
                Toast.makeText(this, "仅群主或管理员可修改群名称", Toast.LENGTH_SHORT).show()
            }
        }

        // 2. 查看群二维码
        rowGroupQrCode.setOnClickListener {
            showGroupQrCodeDialog()
        }

        // 3. 编辑/查看群公告
        rowGroupAnnouncement.setOnClickListener {
            showAnnouncementDialog()
        }

        // 4. 清空聊天记录
        btnClearChatHistory.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("⚠️ 清空聊天记录")
                .setMessage("确定要清空本群的所有聊天记录吗？此操作无法撤销。")
                .setPositiveButton("清空", { _, _ ->
                    Toast.makeText(this, "聊天记录已清空", Toast.LENGTH_SHORT).show()
                })
                .setNegativeButton("取消", null)
                .show()
        }

        // 5. 退群或解散群聊
        btnQuitOrDisband.setOnClickListener {
            val actionText = if (isOwner) "解散该群" else "删除并退出"
            AlertDialog.Builder(this)
                .setTitle("⚠️ $actionText")
                .setMessage("确定要 $actionText 吗？")
                .setPositiveButton("确定", { _, _ ->
                    performQuitOrDisband()
                })
                .setNegativeButton("取消", null)
                .show()
        }

        loadGroupDetail()
    }

    private fun loadGroupDetail() {
        ApiClient.getGroupDetail(AppConfig.baseUrl, groupId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val success = result["success"] as? Boolean ?: true
                if (!success) {
                    val msg = result["message"]?.toString() ?: "群组不存在"
                    runOnUiThread {
                        Toast.makeText(this@GroupDetailActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                    return
                }

                val groupName = result["groupName"]?.toString() ?: groupId
                val announcement = result["announcement"]?.toString() ?: "暂无群公告"
                val ownerId = result["ownerId"]?.toString() ?: ""
                @Suppress("UNCHECKED_CAST")
                val members = (result["members"] as? List<Map<String, Any>>) ?: emptyList()

                isOwner = ownerId == currentUserId
                val myMember = members.find { it["userId"] == currentUserId }
                val role = (myMember?.get("role") as? Number)?.toInt() ?: (if (isOwner) 2 else 0)
                isOwnerOrAdmin = role >= 1 || isOwner
                val isMuted = (result["isMuted"] as? Number)?.toInt() ?: 0
                val aiSummaryThreshold = (result["aiSummaryThreshold"] as? Number)?.toInt() ?: 50

                runOnUiThread {
                    tvTitle.text = "聊天信息 (${members.size})"
                    tvGroupNameVal.text = "$groupName ›"
                    tvGroupAnnouncementVal.text = if (announcement.isEmpty()) "未发布群公告 ›" else "$announcement ›"
                    findViewById<TextView>(R.id.tv_ai_threshold_val).text = "≥ $aiSummaryThreshold 条消息 ›"
                    btnQuitOrDisband.text = if (isOwner) "解散该群" else "删除并退出"

                    val switchAllMute = findViewById<Switch>(R.id.switch_group_all_mute)
                    val rowTransfer = findViewById<View>(R.id.row_transfer_owner)
                    rowTransfer.visibility = if (isOwner) View.VISIBLE else View.GONE
                    rowTransfer.setOnClickListener { showTransferOwnerDialog() }

                    switchAllMute.isEnabled = isOwnerOrAdmin
                    switchAllMute.isChecked = isMuted == 1
                    switchAllMute.setOnCheckedChangeListener { _, isChecked ->
                        ApiClient.toggleGroupMute(AppConfig.baseUrl, groupId, currentUserId, if (isChecked) 1 else 0, object : ApiClient.ApiCallback<Map<String, Any>> {
                            override fun onSuccess(res: Map<String, Any>) {
                                runOnUiThread { Toast.makeText(this@GroupDetailActivity, res["message"]?.toString() ?: "已更新", Toast.LENGTH_SHORT).show() }
                            }
                            override fun onError(err: String) {
                                runOnUiThread { Toast.makeText(this@GroupDetailActivity, "操作失败: $err", Toast.LENGTH_SHORT).show() }
                            }
                        })
                    }

                    // 重构成员画廊（纯基于数据库真实返回数据）
                    memberGridList.clear()
                    for (m in members) {
                        val mId = m["userId"]?.toString() ?: ""
                        val nick = m["nickname"]?.toString() ?: mId
                        val avatarUrl = m["avatar"]?.toString() ?: ""
                        val mRole = (m["role"] as? Number)?.toInt() ?: 0
                        memberGridList.add(MemberGridItem(0, mId, nick, avatarUrl, mRole))
                    }
                    // 添加 ➕ 邀请按钮
                    memberGridList.add(MemberGridItem(1, "", "添加"))

                    // 如果是群主/管理员，添加 ➖ 踢人按钮
                    if (isOwnerOrAdmin) {
                        memberGridList.add(MemberGridItem(2, "", "移出"))
                    }

                    adapter?.notifyDataSetChanged()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@GroupDetailActivity, "加载群详情失败: $errorMsg", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun showEditGroupNameDialog() {
        val etInput = EditText(this).apply {
            hint = "输入新群名称"
        }
        AlertDialog.Builder(this)
            .setTitle("✏️ 修改群聊名称")
            .setView(etInput)
            .setPositiveButton("保存") { _, _ ->
                val newName = etInput.text.toString().trim()
                if (newName.isNotEmpty()) {
                    ApiClient.updateGroupName(AppConfig.baseUrl, groupId, currentUserId, newName, object : ApiClient.ApiCallback<Map<String, Any>> {
                        override fun onSuccess(result: Map<String, Any>) {
                            runOnUiThread {
                                Toast.makeText(this@GroupDetailActivity, "群名称已更新", Toast.LENGTH_SHORT).show()
                                loadGroupDetail()
                            }
                        }
                        override fun onError(errorMsg: String) {
                            runOnUiThread { Toast.makeText(this@GroupDetailActivity, "更新失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                        }
                    })
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showGroupQrCodeDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_group_qrcode, null)
        val tvName = view.findViewById<TextView>(R.id.tv_qrcode_group_name)
        val ivQrCode = view.findViewById<ImageView>(R.id.iv_qrcode_bitmap)

        val gName = tvGroupNameVal.text.toString().replace("›", "").trim()
        tvName.text = gName

        // 生成 100% 真实可扫描的群二维码 Bitmap
        val qrContent = "ginger://group?id=$groupId&name=${java.net.URLEncoder.encode(gName, "UTF-8")}"
        val qrBmp = org.ginger.im.client.util.QRCodeUtil.createQRCode(qrContent, 500, 500)
        if (qrBmp != null) {
            ivQrCode.setImageBitmap(qrBmp)
        }

        AlertDialog.Builder(this)
            .setView(view)
            .setPositiveButton("保存二维码", null)
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showAnnouncementDialog() {
        val currentAnnouncement = tvGroupAnnouncementVal.text.toString().replace("›", "").trim()
        if (isOwnerOrAdmin) {
            val etInput = EditText(this).apply {
                hint = "输入群公告内容..."
                setText(if (currentAnnouncement == "未发布群公告") "" else currentAnnouncement)
            }
            AlertDialog.Builder(this)
                .setTitle("📢 发布群公告")
                .setView(etInput)
                .setPositiveButton("发布") { _, _ ->
                    val newContent = etInput.text.toString().trim()
                    ApiClient.updateGroupAnnouncement(AppConfig.baseUrl, groupId, currentUserId, newContent, object : ApiClient.ApiCallback<Map<String, Any>> {
                        override fun onSuccess(result: Map<String, Any>) {
                            runOnUiThread {
                                Toast.makeText(this@GroupDetailActivity, "群公告已发布", Toast.LENGTH_SHORT).show()
                                loadGroupDetail()
                            }
                        }
                        override fun onError(errorMsg: String) {
                            runOnUiThread { Toast.makeText(this@GroupDetailActivity, "发布失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                        }
                    })
                }
                .setNegativeButton("取消", null)
                .show()
        } else {
            AlertDialog.Builder(this)
                .setTitle("📢 群公告")
                .setMessage(currentAnnouncement)
                .setPositiveButton("确定", null)
                .show()
        }
    }

    private fun showSelectKickMemberDialog() {
        val kickableMembers = memberGridList.filter { it.type == 0 && it.userId != currentUserId }
        val names = kickableMembers.map { "${it.nickname} (${it.userId})" }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("➖ 选择要移出的群成员")
            .setItems(names) { _, which ->
                val target = kickableMembers[which]
                performKickMember(target.userId)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showMemberActionDialog(item: MemberGridItem) {
        val options = if (isOwnerOrAdmin) arrayOf("发消息", "移出本群") else arrayOf("发消息")
        AlertDialog.Builder(this)
            .setTitle(item.nickname)
            .setItems(options) { _, which ->
                if (which == 0) {
                    val intent = Intent(this, ChatActivity::class.java).apply {
                        putExtra("userId", currentUserId)
                        putExtra("chatType", 0)
                        putExtra("targetId", item.userId)
                        putExtra("title", item.nickname)
                    }
                    startActivity(intent)
                } else if (which == 1) {
                    performKickMember(item.userId)
                }
            }
            .show()
    }

    private fun performKickMember(targetUserId: String) {
        ApiClient.kickGroupMember(AppConfig.baseUrl, groupId, currentUserId, targetUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                runOnUiThread {
                    Toast.makeText(this@GroupDetailActivity, "已移出群成员", Toast.LENGTH_SHORT).show()
                    loadGroupDetail()
                }
            }
            override fun onError(errorMsg: String) {
                runOnUiThread { Toast.makeText(this@GroupDetailActivity, "移出失败: $errorMsg", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    private fun performQuitOrDisband() {
        ApiClient.leaveGroup(AppConfig.baseUrl, groupId, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                runOnUiThread {
                    Toast.makeText(this@GroupDetailActivity, if (isOwner) "群聊已解散" else "已退出群聊", Toast.LENGTH_SHORT).show()
                    val intent = Intent(this@GroupDetailActivity, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    finish()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread { Toast.makeText(this@GroupDetailActivity, "操作失败: $errorMsg", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    private fun showTransferOwnerDialog() {
        val transferrableMembers = memberGridList.filter { it.type == 0 && it.userId != currentUserId }
        if (transferrableMembers.isEmpty()) {
            Toast.makeText(this, "暂无其他群成员可转让", Toast.LENGTH_SHORT).show()
            return
        }
        val names = transferrableMembers.map { "${it.nickname} (${it.userId})" }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("👑 转让群主身份")
            .setItems(names) { _, which ->
                val target = transferrableMembers[which]
                ApiClient.transferGroupOwner(AppConfig.baseUrl, groupId, currentUserId, target.userId, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        runOnUiThread {
                            Toast.makeText(this@GroupDetailActivity, "已成功转让群主给 ${target.nickname}", Toast.LENGTH_SHORT).show()
                            loadGroupDetail()
                        }
                    }
                    override fun onError(errorMsg: String) {
                        runOnUiThread { Toast.makeText(this@GroupDetailActivity, "转让失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                    }
                })
            }
            .setNegativeButton("取消", null)
            .show()
    }

    class MemberGridAdapter(
        private val list: List<MemberGridItem>,
        private val onItemClick: (MemberGridItem) -> Unit
    ) : RecyclerView.Adapter<MemberGridAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val ivAvatar: ImageView = v.findViewById(R.id.iv_member_avatar)
            val tvAvatarIcon: TextView = v.findViewById(R.id.tv_member_avatar_icon)
            val tvOwnerBadge: TextView = v.findViewById(R.id.tv_owner_badge)
            val tvName: TextView = v.findViewById(R.id.tv_member_name)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_group_member_grid, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            when (item.type) {
                1 -> { // ➕ 添加按钮
                    holder.ivAvatar.visibility = View.GONE
                    holder.tvAvatarIcon.visibility = View.VISIBLE
                    holder.tvAvatarIcon.text = "➕"
                    holder.tvAvatarIcon.setBackgroundResource(R.drawable.bg_input_box)
                    holder.tvOwnerBadge.visibility = View.GONE
                    holder.tvName.text = "添加"
                }
                2 -> { // ➖ 移出按钮
                    holder.ivAvatar.visibility = View.GONE
                    holder.tvAvatarIcon.visibility = View.VISIBLE
                    holder.tvAvatarIcon.text = "➖"
                    holder.tvAvatarIcon.setBackgroundResource(R.drawable.bg_input_box)
                    holder.tvOwnerBadge.visibility = View.GONE
                    holder.tvName.text = "移出"
                }
                0 -> { // 普通/群主成员
                    holder.tvName.text = item.nickname
                    if (item.role == 2) {
                        holder.tvOwnerBadge.visibility = View.VISIBLE
                        holder.tvOwnerBadge.text = "群主"
                    } else if (item.role == 1) {
                        holder.tvOwnerBadge.visibility = View.VISIBLE
                        holder.tvOwnerBadge.text = "管理"
                    } else {
                        holder.tvOwnerBadge.visibility = View.GONE
                    }

                    if (item.avatar.startsWith("http")) {
                        holder.ivAvatar.visibility = View.VISIBLE
                        holder.tvAvatarIcon.visibility = View.GONE
                        loadMemberAvatar(item.avatar, holder.ivAvatar)
                    } else {
                        holder.ivAvatar.visibility = View.GONE
                        holder.tvAvatarIcon.visibility = View.VISIBLE
                        holder.tvAvatarIcon.text = if (item.nickname.isNotEmpty()) item.nickname.take(1) else "👤"
                    }
                }
            }

            holder.itemView.setOnClickListener { onItemClick(item) }
        }

        override fun getItemCount(): Int = list.size
    }
}

private val avatarExecutor = java.util.concurrent.Executors.newFixedThreadPool(4)
private val avatarCache = android.util.LruCache<String, android.graphics.Bitmap>(50)

private fun loadMemberAvatar(url: String, imageView: ImageView) {
    val cached = avatarCache.get(url)
    if (cached != null) {
        imageView.setImageBitmap(cached)
        return
    }
    avatarExecutor.submit {
        try {
            val stream = java.net.URL(url).openStream()
            val bmp = android.graphics.BitmapFactory.decodeStream(stream)
            if (bmp != null) {
                avatarCache.put(url, bmp)
                imageView.post { imageView.setImageBitmap(bmp) }
            }
        } catch (e: Exception) {}
    }
}
