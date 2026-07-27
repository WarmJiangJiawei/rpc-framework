package org.ginger.im.client.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import org.ginger.im.client.R
import org.ginger.im.client.viewmodel.ChatViewModel

/**
 * Kotlin 架构 LoginActivity
 *
 * @author ginger
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var etHost: EditText
    private lateinit var etPort: EditText
    private lateinit var etToken: EditText
    private lateinit var btnConnect: Button
    private lateinit var tvStatus: TextView

    private lateinit var viewModel: ChatViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        etHost = findViewById(R.id.et_host)
        etPort = findViewById(R.id.et_port)
        etToken = findViewById(R.id.et_token)
        btnConnect = findViewById(R.id.btn_connect)
        tvStatus = findViewById(R.id.tv_status)

        viewModel = ViewModelProvider(this)[ChatViewModel::class.java]

        viewModel.connectionStatusLiveData.observe(this) { status ->
            tvStatus.text = status
        }

        viewModel.isConnectedLiveData.observe(this) { isConnected ->
            if (isConnected) {
                Toast.makeText(this, "TCP Socket 鉴权成功已上线！", Toast.LENGTH_SHORT).show()
                val intent = Intent(this, MainActivity::class.java)
                startActivity(intent)
                finish()
            }
        }

        btnConnect.setOnClickListener {
            val host = etHost.text.toString().trim()
            val portStr = etPort.text.toString().trim()
            val token = etToken.text.toString().trim()

            if (host.isEmpty() || portStr.isEmpty() || token.isEmpty()) {
                Toast.makeText(this, "请完整填写网关配置与 Token", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val port = portStr.toInt()
            viewModel.connect(host, port, token)
        }
    }
}
