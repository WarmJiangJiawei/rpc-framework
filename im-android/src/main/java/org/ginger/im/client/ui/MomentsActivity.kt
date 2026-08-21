package org.ginger.im.client.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.network.ImTcpClient
import java.util.*

/**
 * 微信 1:1 风格朋友圈 Activity (生活化 Mock 数据、自带照片展示与右上角 📷 ➕ 弹窗发布)
 *
 * @author ginger
 */
class MomentsActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnPublishDialog: TextView
    private lateinit var rvMoments: RecyclerView
    private lateinit var momentsAdapter: MomentsAdapter
    private val momentsList = ArrayList<MomentModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_moments)

        btnBack = findViewById(R.id.btn_moments_back)
        btnPublishDialog = findViewById(R.id.btn_publish_dialog)
        rvMoments = findViewById(R.id.rv_moments)

        btnBack.setOnClickListener {
            finish()
        }

        // 右上角 📷 ➕ 点击触发发布弹窗
        btnPublishDialog.setOnClickListener {
            showPublishDialog()
        }

        rvMoments.layoutManager = LinearLayoutManager(this)
        momentsAdapter = MomentsAdapter(momentsList) { moment ->
            // 点赞逻辑处理
            moment.isLiked = !moment.isLiked
            if (moment.isLiked) {
                moment.likesCount++
                moment.likedBy = if (moment.likedBy.isEmpty()) "我" else "我, " + moment.likedBy
            } else {
                moment.likesCount--
                moment.likedBy = moment.likedBy.replace("我, ", "").replace("我", "")
            }
            momentsAdapter.notifyDataSetChanged()
        }
        rvMoments.adapter = momentsAdapter

        loadLifeMomentsData()
    }

    /**
     * 弹出朋友圈发布对话框 (支持附带照片)
     */
    private fun showPublishDialog() {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(32, 24, 32, 24)
        }

        val etInput = EditText(this).apply {
            hint = "这一刻的想法..."
            minLines = 3
            background = getDrawable(android.R.drawable.editbox_background)
            setPadding(16, 16, 16, 16)
        }
        val cbAddPhoto = CheckBox(this).apply {
            text = "📷 附带生活随手拍照片"
            isChecked = true
            textSize = 14f
            setPadding(0, 16, 0, 16)
        }

        layout.addView(etInput)
        layout.addView(cbAddPhoto)

        AlertDialog.Builder(this)
            .setTitle("📷 发布朋友圈动态")
            .setView(layout)
            .setPositiveButton("发布") { dialog, _ ->
                val content = etInput.text.toString().trim()
                if (content.isEmpty()) {
                    Toast.makeText(this, "请输入动态内容", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val currentUserId = ImTcpClient.userId.ifEmpty { "user_1" }
                val photoDesc = if (cbAddPhoto.isChecked) "🖼️ [照片] 个人生活随手拍.jpg 📸✨" else ""

                val newMoment = MomentModel(
                    id = UUID.randomUUID().toString(),
                    avatarEmoji = "😎",
                    nickname = "我 ($currentUserId)",
                    publishTime = "刚刚",
                    content = content,
                    imageUrl = photoDesc,
                    likesCount = 1,
                    likedBy = "我",
                    comments = mutableListOf(Pair("系统小助手", "发布成功！快邀请好友来互动吧 🎉"))
                )

                momentsList.add(0, newMoment)
                momentsAdapter.notifyItemInserted(0)
                rvMoments.scrollToPosition(0)
                Toast.makeText(this, "朋友圈动态发布成功！", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /**
     * 加载真实温情的生活化 Mock 朋友圈数据
     */
    private fun loadLifeMomentsData() {
        momentsList.clear()

        // 1. 生活 Mock 1: 下午茶与咖啡
        momentsList.add(
            MomentModel(
                id = "m1",
                avatarEmoji = "🥑",
                nickname = "小甜甜 (Sunny)",
                publishTime = "15分钟前",
                content = "阳光明媚的周末午后 ☕️ 终于打卡了想去很久的这家网红咖啡店，提拉米苏配冰拿铁味道超棒！生活需要甜甜的惬意~ 🍰✨",
                imageUrl = "🖼️ [照片] 阳光咖啡馆与精致提拉米苏甜点.jpg 🍰☕",
                likesCount = 6,
                likedBy = "阿杰, 开发者小王, 导师, 4人点赞",
                comments = mutableListOf(
                    Pair("阿杰", "在哪家店？求推荐地址下次带我一个！"),
                    Pair("小甜甜", "就在城南那家，周末人蛮多的要早点去哦~")
                )
            )
        )

        // 2. 生活 Mock 2: 萌宠日常
        momentsList.add(
            MomentModel(
                id = "m2",
                avatarEmoji = "🐱",
                nickname = "元气少女喵",
                publishTime = "1小时前",
                content = "主子今天又把猫粮撒了一地 😿 叫它还一脸理直气壮地躺着卖萌，真是拿你没办法~ 来看萌猫特写！🐾🐈",
                imageUrl = "🖼️ [照片] 萌宠英短猫咪发呆特写照.jpg 🐾🐱",
                likesCount = 4,
                likedBy = "我, 小甜甜, 3人点赞",
                comments = mutableListOf(
                    Pair("我", "哈哈哈哈太可爱了吧，好想捏捏它的肉垫！"),
                    Pair("元气少女喵", "随时欢迎来我家撸猫！")
                )
            )
        )

        // 3. 生活 Mock 3: 户外露营
        momentsList.add(
            MomentModel(
                id = "m3",
                avatarEmoji = "🏕️",
                nickname = "户外达人阿杰",
                publishTime = "3小时前",
                content = "远离城市的喧嚣！周末跟朋友去山顶露营⛺️ 晚上看到了满天的繁星，野餐篝火晚会太治愈了~ 🌟✨",
                imageUrl = "🖼️ [照片] 山顶星空露营与温馨篝火晚会.jpg 🌌🔥",
                likesCount = 7,
                likedBy = "周五见, 小甜甜, 张三, 4人点赞",
                comments = mutableListOf(
                    Pair("周五见", "太酷了！下次露营记得喊我！")
                )
            )
        )

        // 4. 生活 Mock 4: 深夜美食
        momentsList.add(
            MomentModel(
                id = "m4",
                avatarEmoji = "🍜",
                nickname = "夜猫子小王",
                publishTime = "昨天 23:15",
                content = "深夜食堂时刻！加完班来一碗热气腾腾的豚骨拉面，加蛋加叉烧，瞬间满血复活 🍜😋",
                imageUrl = "🖼️ [照片] 诱人的深夜浓汤豚骨拉面.jpg 🍲",
                likesCount = 3,
                likedBy = "阿杰, 2人点赞",
                comments = mutableListOf(
                    Pair("阿杰", "深夜放毒，太罪恶了！我也饿了...")
                )
            )
        )

        momentsAdapter.notifyDataSetChanged()
    }

    data class MomentModel(
        val id: String,
        val avatarEmoji: String,
        val nickname: String,
        val publishTime: String,
        val content: String,
        val imageUrl: String = "",
        var likesCount: Int,
        var likedBy: String,
        var isLiked: Boolean = false,
        val comments: MutableList<Pair<String, String>>
    )

    class MomentsAdapter(
        private val list: List<MomentModel>,
        private val onLikeClick: (MomentModel) -> Unit
    ) : RecyclerView.Adapter<MomentsAdapter.ViewHolder>() {

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvAvatar: TextView = view.findViewById(R.id.tv_item_avatar)
            val tvNickname: TextView = view.findViewById(R.id.tv_item_nickname)
            val tvTime: TextView = view.findViewById(R.id.tv_item_time)
            val tvContent: TextView = view.findViewById(R.id.tv_item_content)
            val tvImage: TextView = view.findViewById(R.id.tv_item_image)
            val tvLikes: TextView = view.findViewById(R.id.tv_item_likes)
            val tvComments: TextView = view.findViewById(R.id.tv_item_comments)
            val btnLike: TextView = view.findViewById(R.id.btn_item_like)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_moment, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            holder.tvAvatar.text = item.avatarEmoji
            holder.tvNickname.text = item.nickname
            holder.tvTime.text = item.publishTime
            holder.tvContent.text = item.content

            if (item.imageUrl.isNotEmpty()) {
                holder.tvImage.visibility = View.VISIBLE
                holder.tvImage.text = item.imageUrl
            } else {
                holder.tvImage.visibility = View.GONE
            }

            if (item.likedBy.isNotEmpty()) {
                holder.tvLikes.visibility = View.VISIBLE
                holder.tvLikes.text = "👍 " + item.likedBy
            } else {
                holder.tvLikes.visibility = View.GONE
            }

            if (item.comments.isNotEmpty()) {
                holder.tvComments.visibility = View.VISIBLE
                val sb = StringBuilder()
                for ((user, comment) in item.comments) {
                    sb.append("💬 ").append(user).append(": ").append(comment).append("\n")
                }
                holder.tvComments.text = sb.toString().trim()
            } else {
                holder.tvComments.visibility = View.GONE
            }

            holder.btnLike.setOnClickListener {
                onLikeClick(item)
            }
        }

        override fun getItemCount(): Int = list.size
    }
}
