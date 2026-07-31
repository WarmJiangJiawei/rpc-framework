package org.ginger.im.client.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient

/**
 * 商业级群组详细信息与管理 Activity
 * 支持群成员九宫格展示、管理员/群主剔除成员、编辑群公告
 *
 * @author ginger
 */
class GroupDetailActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var tvTitle: TextView
    private lateinit var rvMembers: RecyclerView
    private lateinit var btnEditAnnouncement: TextView
    private lateinit var tvAnnouncement: TextView

    private var currentUserId: String = ""
    private var groupId: String = ""
    private var isOwnerOrAdmin: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_detail)

        currentUserId = intent.getStringExtra("currentUserId") ?: ""
        groupId = intent.getStringExtra("groupId") ?: ""

        btnBack = findViewById(R.id.btn_group_detail_back)
        tvTitle = findViewById(R.id.tv_group_detail_title)
        rvMembers = findViewById(R.id.rv_group_members)
        btnEditAnnouncement = findViewById(R.id.btn_edit_announcement)
        tvAnnouncement = findViewById(R.id.tv_announcement_content)

        btnBack.setOnClickListener { finish() }

        rvMembers.layoutManager = GridLayoutManager(this, 4)

        btnEditAnnouncement.setOnClickListener {
            if (!isOwnerOrAdmin) {
                Toast.makeText(this, "仅群主或管理员可编辑群公告", Toast.LENGTH_SHORT).show()
            } else {
                showEditAnnouncementDialog()
            }
        }

        loadGroupDetail()
    }

    private fun loadGroupDetail() {
        ApiClient.getGroupDetail(AppConfig.baseUrl, groupId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val groupName = result["groupName"]?.toString() ?: groupId
                val announcement = result["announcement"]?.toString() ?: "暂无群公告"
                @Suppress("UNCHECKED_CAST")
                val memberList = result["members"] as? List<Map<String, Any>> ?: emptyList()

                // 判断当前用户角色
                val myMember = memberList.find { it["userId"] == currentUserId }
                val role = (myMember?.get("role") as? Number)?.toInt() ?: 0
                isOwnerOrAdmin = role >= 1

                runOnUiThread {
                    tvTitle.text = "群聊信息 ($groupName)"
                    tvAnnouncement.text = announcement
                    btnEditAnnouncement.visibility = if (isOwnerOrAdmin) View.VISIBLE else View.GONE
                    rvMembers.adapter = MemberAdapter(memberList, isOwnerOrAdmin) { member ->
                        if (isOwnerOrAdmin && member["userId"] != currentUserId) {
                            showKickDialog(member["userId"]?.toString() ?: "")
                        }
                    }
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread { Toast.makeText(this@GroupDetailActivity, "加载群详情失败: $errorMsg", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    private fun showEditAnnouncementDialog() {
        val etInput = EditText(this).apply {
            hint = "输入最新群公告内容..."
            setText(tvAnnouncement.text)
        }
        AlertDialog.Builder(this)
            .setTitle("✏️ 发布群公告")
            .setView(etInput)
            .setPositiveButton("发布") { _, _ ->
                val newText = etInput.text.toString().trim()
                if (newText.isNotEmpty()) {
                    updateAnnouncement(newText)
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun updateAnnouncement(newText: String) {
        ApiClient.updateGroupAnnouncement(AppConfig.baseUrl, groupId, currentUserId, newText, object : ApiClient.ApiCallback<Map<String, Any>> {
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

    private fun showKickDialog(targetUserId: String) {
        AlertDialog.Builder(this)
            .setTitle("🚪 移出群成员")
            .setMessage("确定要将成员 \"$targetUserId\" 移出本群吗？")
            .setPositiveButton("移出") { _, _ ->
                ApiClient.kickGroupMember(AppConfig.baseUrl, groupId, currentUserId, targetUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        runOnUiThread {
                            Toast.makeText(this@GroupDetailActivity, "已将 $targetUserId 移出群聊", Toast.LENGTH_SHORT).show()
                            loadGroupDetail()
                        }
                    }
                    override fun onError(errorMsg: String) {
                        runOnUiThread { Toast.makeText(this@GroupDetailActivity, "操作失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                    }
                })
            }
            .setNegativeButton("取消", null)
            .show()
    }

    class MemberAdapter(
        private val items: List<Map<String, Any>>,
        private val canKick: Boolean,
        private val onItemClick: (Map<String, Any>) -> Unit
    ) : RecyclerView.Adapter<MemberAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvNickname: TextView = v.findViewById(R.id.tv_member_nickname)
            val tvRole: TextView = v.findViewById(R.id.tv_member_role)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_group_member, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val nickname = item["nickname"]?.toString() ?: ""
            val role = (item["role"] as? Number)?.toInt() ?: 0

            holder.tvNickname.text = nickname

            if (role == 2) {
                holder.tvRole.visibility = View.VISIBLE
                holder.tvRole.text = "群主"
            } else if (role == 1) {
                holder.tvRole.visibility = View.VISIBLE
                holder.tvRole.text = "管理员"
            } else {
                holder.tvRole.visibility = View.GONE
            }

            holder.itemView.setOnClickListener { onItemClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}
