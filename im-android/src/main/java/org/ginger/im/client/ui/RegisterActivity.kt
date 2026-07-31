package org.ginger.im.client.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient

/**
 * 专属注册新账号 Activity
 * 包含账号 ID、输入密码、再次确认密码三重校验，对接后台 JPA MySQL 加盐注册接口
 *
 * @author ginger
 */
class RegisterActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var etRegUserId: EditText
    private lateinit var etRegPassword: EditText
    private lateinit var etRegConfirmPassword: EditText
    private lateinit var btnDoRegister: Button
    private lateinit var tvRegStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        btnBack = findViewById(R.id.btn_back)
        etRegUserId = findViewById(R.id.et_reg_user_id)
        etRegPassword = findViewById(R.id.et_reg_password)
        etRegConfirmPassword = findViewById(R.id.et_reg_confirm_password)
        btnDoRegister = findViewById(R.id.btn_do_register)
        tvRegStatus = findViewById(R.id.tv_reg_status)

        btnBack.setOnClickListener { finish() }

        btnDoRegister.setOnClickListener {
            val userId = etRegUserId.text.toString().trim()
            val password = etRegPassword.text.toString().trim()
            val confirmPassword = etRegConfirmPassword.text.toString().trim()

            if (userId.isEmpty()) {
                Toast.makeText(this, "请输入要注册的账号 ID", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (password.length < 6) {
                Toast.makeText(this, "密码长度至少需要 6 位", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // 【关键校验】：两次确认密码必须一致
            if (password != confirmPassword) {
                Toast.makeText(this, "两次输入的密码不一致，请重新检查", Toast.LENGTH_LONG).show()
                etRegConfirmPassword.requestFocus()
                return@setOnClickListener
            }

            tvRegStatus.text = "正在注册账号..."
            val baseUrl = AppConfig.baseUrl

            // 对接后端 JPA 加盐注册 API
            ApiClient.register(baseUrl, userId, password, object : ApiClient.ApiCallback<Map<String, Any>> {
                override fun onSuccess(result: Map<String, Any>) {
                    runOnUiThread {
                        Toast.makeText(this@RegisterActivity, "账号注册成功！已为您自动填写账号", Toast.LENGTH_SHORT).show()
                        val data = Intent().apply {
                            putExtra("registeredUserId", userId)
                        }
                        setResult(Activity.RESULT_OK, data)
                        finish()
                    }
                }

                override fun onError(errorMsg: String) {
                    runOnUiThread {
                        tvRegStatus.text = "注册失败: $errorMsg"
                        Toast.makeText(this@RegisterActivity, "注册失败: $errorMsg", Toast.LENGTH_LONG).show()
                    }
                }
            })
        }
    }
}
