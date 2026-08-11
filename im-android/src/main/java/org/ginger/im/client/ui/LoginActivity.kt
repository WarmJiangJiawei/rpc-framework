package org.ginger.im.client.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.viewmodel.ChatViewModel

/**
 * 微信风格极简 IM 登录 Activity
 * 支持唤起 RegisterActivity 完成注册并自动回填账号
 *
 * @author ginger
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var etUserId: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var tvRegisterLink: TextView
    private lateinit var tvForgotPassword: TextView
    private lateinit var tvStatus: TextView

    private lateinit var viewModel: ChatViewModel

    // 注册页面返回的回调处理：自动把注册好的账号填入登录框！
    private val registerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val registeredUserId = result.data?.getStringExtra("registeredUserId")
            if (!registeredUserId.isNullOrEmpty()) {
                etUserId.setText(registeredUserId)
                etPassword.text.clear()
                etPassword.requestFocus()
                tvStatus.text = "● 注册成功！请填写密码点击登录"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        etUserId = findViewById(R.id.et_user_id)
        etPassword = findViewById(R.id.et_password)
        btnLogin = findViewById(R.id.btn_login)
        tvRegisterLink = findViewById(R.id.tv_register_link)
        tvForgotPassword = findViewById(R.id.tv_forgot_password)
        tvStatus = findViewById(R.id.tv_status)

        viewModel = ViewModelProvider(this)[ChatViewModel::class.java]

        val kickReason = intent.getStringExtra("kickReason")
        if (!kickReason.isNullOrEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("⚠️ 强制下线通知")
                .setMessage(kickReason)
                .setPositiveButton("我知道了", null)
                .show()
        }

        viewModel.connectionStatusLiveData.observe(this) { status ->
            tvStatus.text = status
        }

        viewModel.isConnectedLiveData.observe(this) { isConnected ->
            if (isConnected) {
                runOnUiThread {
                    Toast.makeText(this, "登录成功，状态：在线！", Toast.LENGTH_SHORT).show()
                    val intent = Intent(this, MainActivity::class.java).apply {
                        putExtra("userId", etUserId.text.toString().trim())
                    }
                    startActivity(intent)
                    finish()
                }
            }
        }

        // 1. 登录按钮点击事件
        btnLogin.setOnClickListener {
            val userId = etUserId.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (userId.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "请填写账号或密码", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            ImTcpClient.resetKickoutState() // 重置强踢下线标志，允许再次正常登录！

            tvStatus.text = "正在登录..."
            val baseUrl = AppConfig.baseUrl

            ApiClient.login(baseUrl, userId, password, object : ApiClient.ApiCallback<Map<String, Any>> {
                override fun onSuccess(result: Map<String, Any>) {
                    val token = result["token"]?.toString() ?: ""
                    val gateway = result["gateway"]?.toString() ?: "127.0.0.1:52025"

                    val parts = gateway.split(":")
                    var gwHost = parts[0]
                    val gwPort = if (parts.size > 1) parts[1].toInt() else 52025

                    if (gwHost == "127.0.0.1" || gwHost == "localhost") {
                        if (AppConfig.businessHost == "10.0.2.2") gwHost = "10.0.2.2"
                    }

                    // 发起 Socket 接入与 0x01 Token 鉴权握手
                    viewModel.connect(gwHost, gwPort, token, userId)
                }

                override fun onError(errorMsg: String) {
                    runOnUiThread {
                        tvStatus.text = "登录失败: $errorMsg"
                        Toast.makeText(this@LoginActivity, "登录失败: $errorMsg", Toast.LENGTH_LONG).show()
                    }
                }
            })
        }

        // 2. 点击“注册账号”跳转到专属 RegisterActivity
        tvRegisterLink.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            registerLauncher.launch(intent)
        }

        // 3. 找回密码
        tvForgotPassword.setOnClickListener {
            Toast.makeText(this, "请联系系统管理员重置密码", Toast.LENGTH_SHORT).show()
        }
    }
}
