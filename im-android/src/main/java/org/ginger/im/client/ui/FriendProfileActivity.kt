package org.ginger.im.client.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient

/**
 * 微信 1:1 风格好友详细资料与名片 Activity
 *
 * @author ginger
 */
class FriendProfileActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var tvNickname: TextView
    private lateinit var tvUserId: TextView
    private lateinit var btnSendMsg: Button
    private lateinit var btnDeleteFriend: Button

    private var currentUserId: String = ""
    private var friendId: String = ""
    private var friendNickname: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_friend_profile)

        currentUserId = intent.getStringExtra("currentUserId") ?: ""
        friendId = intent.getStringExtra("friendId") ?: ""
        friendNickname = intent.getStringExtra("friendNickname") ?: friendId

        btnBack = findViewById(R.id.btn_profile_back)
        tvNickname = findViewById(R.id.tv_profile_nickname)
        tvUserId = findViewById(R.id.tv_profile_user_id)
        btnSendMsg = findViewById(R.id.btn_profile_send_msg)
        btnDeleteFriend = findViewById(R.id.btn_profile_delete_friend)

        btnBack.setOnClickListener { finish() }

        tvNickname.text = friendNickname
        tvUserId.text = "账号: $friendId"

        // 点击 "发消息" 按钮，调起对话框 Activity
        btnSendMsg.setOnClickListener {
            val intent = Intent(this, ChatActivity::class.java).apply {
                putExtra("userId", currentUserId)
                putExtra("targetId", friendId)
                putExtra("isGroup", false)
                putExtra("chatType", 0)
                putExtra("title", friendNickname)
            }
            startActivity(intent)
            finish()
        }

        // 点击 "删除好友" 按钮，调起单向删除确认弹窗
        btnDeleteFriend.setOnClickListener {
            showDeleteDialog()
        }

        val rowUserQrCode = findViewById<android.view.View>(R.id.row_user_qrcode)
        rowUserQrCode.setOnClickListener {
            showUserQrCodeDialog()
        }
    }

    private fun showUserQrCodeDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_user_qrcode, null)
        val tvName = view.findViewById<TextView>(R.id.tv_qrcode_user_name)
        val tvId = view.findViewById<TextView>(R.id.tv_qrcode_user_id)
        val ivQrCode = view.findViewById<android.widget.ImageView>(R.id.iv_user_qrcode_bitmap)

        tvName.text = friendNickname
        tvId.text = "微信号: $friendId"

        // 生成 100% 真实可扫描的个人二维码 Bitmap
        val qrContent = "ginger://user?id=$friendId&nickname=${java.net.URLEncoder.encode(friendNickname, "UTF-8")}"
        val qrBmp = org.ginger.im.client.util.QRCodeUtil.createQRCode(qrContent, 500, 500)
        if (qrBmp != null) {
            ivQrCode.setImageBitmap(qrBmp)
        }

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(view)
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun showDeleteDialog() {
        AlertDialog.Builder(this)
            .setTitle("🗑️ 删除联系人")
            .setMessage("确定要删除联系人 \"$friendNickname\" 吗？\n将仅从您的通讯录中单向移除。")
            .setPositiveButton("删除") { _, _ ->
                ApiClient.deleteFriend(AppConfig.baseUrl, currentUserId, friendId, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        runOnUiThread {
                            Toast.makeText(this@FriendProfileActivity, "已删除好友 $friendNickname", Toast.LENGTH_SHORT).show()
                            // 关键修复：删除好友后清除中间的 ChatActivity 实例，直接回到主界面（会话列表）
                            val intent = Intent(this@FriendProfileActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra("userId", currentUserId)
                            }
                            startActivity(intent)
                            finish()
                        }
                    }
                    override fun onError(errorMsg: String) {
                        runOnUiThread { Toast.makeText(this@FriendProfileActivity, "删除失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                    }
                })
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
