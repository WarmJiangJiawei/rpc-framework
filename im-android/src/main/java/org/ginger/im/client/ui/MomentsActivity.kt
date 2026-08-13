package org.ginger.im.client.ui

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.network.ImTcpClient

/**
 * 微信朋友圈动态 UI 交互 Activity
 *
 * @author ginger
 */
class MomentsActivity : AppCompatActivity() {

    private lateinit var etContent: EditText
    private lateinit var btnPublish: Button
    private lateinit var rvMoments: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_moments)

        title = "朋友圈"

        etContent = findViewById(R.id.et_feed_content)
        btnPublish = findViewById(R.id.btn_publish_feed)
        rvMoments = findViewById(R.id.rv_moments)

        rvMoments.layoutManager = LinearLayoutManager(this)

        btnPublish.setOnClickListener {
            val content = etContent.text.toString().trim()
            if (content.isEmpty()) {
                Toast.makeText(this, "请输入朋友圈动态内容", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // 发送 HTTP 异步发布朋友圈
            publishFeed(content)
        }

        loadMomentsTimeline()
    }

    private fun publishFeed(content: String) {
        val userId = ImTcpClient.userId.ifEmpty { "user_1" }
        val url = "http://10.0.2.2:8081/api/business/feed/publish"

        val jsonPayload = """
            {
                "userId": "$userId",
                "content": "$content"
            }
        """.trimIndent()

        ExecutorsHolder.executor.submit {
            try {
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.outputStream.write(jsonPayload.toByteArray(Charsets.UTF_8))

                val code = conn.responseCode
                runOnUiThread {
                    if (code == 200) {
                        Toast.makeText(this, "朋友圈动态发布成功！", Toast.LENGTH_SHORT).show()
                        etContent.setText("")
                        loadMomentsTimeline()
                    } else {
                        Toast.makeText(this, "发布失败(HTTP $code)", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "发布异常: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun loadMomentsTimeline() {
        val userId = ImTcpClient.userId.ifEmpty { "user_1" }
        val url = "http://10.0.2.2:8081/api/business/feed/timeline?userId=$userId&page=0&size=20"

        ExecutorsHolder.executor.submit {
            try {
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "GET"

                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().readText()
                    runOnUiThread {
                        // 时间线列表更新成功
                    }
                }
            } catch (e: Exception) {}
        }
    }

    private object ExecutorsHolder {
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    }
}
