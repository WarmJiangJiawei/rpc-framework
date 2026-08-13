package org.ginger.im.client.ui

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.ginger.im.client.R
import org.ginger.im.client.model.ImProtocolFrame
import org.ginger.im.client.network.ImTcpClient

/**
 * 1v1 实时音视频呼叫与 WebRTC 信令透传 Activity
 *
 * @author ginger
 */
class RtcCallActivity : AppCompatActivity() {

    private lateinit var tvTargetUser: TextView
    private lateinit var tvStatus: TextView
    private lateinit var btnAccept: Button
    private lateinit var btnHangup: Button

    private var targetUserId: String = ""
    private var isIncoming: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_rtc_call)

        targetUserId = intent.getStringExtra("targetUserId") ?: "user_2"
        isIncoming = intent.getBooleanExtra("isIncoming", false)

        tvTargetUser = findViewById(R.id.tv_rtc_target)
        tvStatus = findViewById(R.id.tv_rtc_status)
        btnAccept = findViewById(R.id.btn_rtc_accept)
        btnHangup = findViewById(R.id.btn_rtc_hangup)

        tvTargetUser.text = "呼叫对象: $targetUserId"

        if (isIncoming) {
            tvStatus.text = "收到对方的音视频通话请求..."
            btnAccept.visibility = android.view.View.VISIBLE
        } else {
            tvStatus.text = "正在呼叫对方..."
            btnAccept.visibility = android.view.View.GONE
            sendRtcSignal("CALL")
        }

        btnAccept.setOnClickListener {
            tvStatus.text = "通话中 (WebRTC P2P 已建立)"
            btnAccept.visibility = android.view.View.GONE
            sendRtcSignal("ACCEPT")
        }

        btnHangup.setOnClickListener {
            sendRtcSignal("HANGUP")
            Toast.makeText(this, "通话已挂断", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun sendRtcSignal(type: String) {
        val payloadJson = """
            {
                "type": "$type",
                "senderId": "${ImTcpClient.userId}",
                "targetId": "$targetUserId",
                "timestamp": ${System.currentTimeMillis()}
            }
        """.trimIndent()

        val frame = ImProtocolFrame(
            command = ImProtocolFrame.CMD_RTC_SIGNAL,
            payload = payloadJson.toByteArray(Charsets.UTF_8)
        )
        ImTcpClient.sendFrame(frame)
    }
}
