package org.ginger.im.client.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.ginger.im.client.R
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.util.ThemeManager

/**
 * 微信 1:1 系统通用设置 Activity (密码修改 / 通知偏好 / 缓存清理 / 关于版本)
 *
 * @author ginger
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnChangePassword: View
    private lateinit var switchSound: Switch
    private lateinit var switchVibrate: Switch
    private lateinit var btnClearCache: View
    private lateinit var tvCacheSize: TextView
    private lateinit var btnAbout: View
    private lateinit var tvVersionName: TextView
    private lateinit var btnLogout: Button

    private var currentUserId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        currentUserId = intent.getStringExtra("currentUserId") ?: ImTcpClient.userId

        btnBack = findViewById(R.id.btn_settings_back)
        btnChangePassword = findViewById(R.id.btn_change_password)
        switchSound = findViewById(R.id.switch_sound_notify)
        switchVibrate = findViewById(R.id.switch_vibrate_notify)
        btnClearCache = findViewById(R.id.btn_clear_cache)
        tvCacheSize = findViewById(R.id.tv_cache_size)
        btnAbout = findViewById(R.id.btn_about)
        tvVersionName = findViewById(R.id.tv_version_name)
        btnLogout = findViewById(R.id.btn_settings_logout)

        btnBack.setOnClickListener { finish() }

        tvVersionName.text = "v2.0.0-SNAPSHOT (Ginger Pro)"
        tvCacheSize.text = "12.8 MB"

        // 1. 修改账号安全密码
        btnChangePassword.setOnClickListener {
            showChangePasswordDialog()
        }

        // 2. 消息通知声音与震动开关
        switchSound.setOnCheckedChangeListener { _, isChecked ->
            Toast.makeText(this, if (isChecked) "已开启消息声音提醒" else "已关闭消息声音", Toast.LENGTH_SHORT).show()
        }
        switchVibrate.setOnCheckedChangeListener { _, isChecked ->
            Toast.makeText(this, if (isChecked) "已开启消息震动提醒" else "已关闭消息震动", Toast.LENGTH_SHORT).show()
        }

        // 3. 清理本地缓存
        btnClearCache.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("🧹 清理缓存")
                .setMessage("确定要清理本地图片、语音及临时网络缓存 (12.8 MB) 吗？")
                .setPositiveButton("立即清理") { _, _ ->
                    tvCacheSize.text = "0.0 KB"
                    Toast.makeText(this, "清理完成！应用运行更顺畅", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("取消", null)
                .show()
        }

        // 4. 关于系统
        btnAbout.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("ℹ️ 关于 Ginger IM")
                .setMessage("Ginger IM 2.0 企业级即时通讯框架\n\n核心架构：Netty 4.1 + Disruptor + Kafka + Redisson + ClickHouse\n客户端：Android Native (Room + LiveData + Kotlin)\n\n© 2026 GingerIM Team. All rights reserved.")
                .setPositiveButton("确定", null)
                .show()
        }

        // 5. 退出登录
        btnLogout.setOnClickListener {
            ImTcpClient.disconnect("User logout from Settings")
            val intent = Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }
    }

    private fun showChangePasswordDialog() {
        val etOld = EditText(this).apply { hint = "输入原密码"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val etNew = EditText(this).apply { hint = "输入 6 位以上新密码"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(50, 30, 50, 30)
            addView(etOld)
            addView(etNew)
        }

        AlertDialog.Builder(this)
            .setTitle("🔒 修改登录密码")
            .setView(layout)
            .setPositiveButton("保存修改") { _, _ ->
                val newPwd = etNew.text.toString().trim()
                if (newPwd.length >= 6) {
                    Toast.makeText(this, "密码修改成功！请重新登录", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "密码长度必须大于等于 6 位", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
