package org.ginger.im.client.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Camera
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import java.net.URLDecoder
import java.util.EnumMap

/**
 * 微信 1:1 相机【扫一扫】Activity
 * 支持调起摄像头实时扫描个人二维码或群二维码，自动识别并调起加好友或加入群聊
 *
 * @author ginger
 */
@Suppress("DEPRECATION")
class ScanQrCodeActivity : AppCompatActivity(), SurfaceHolder.Callback, Camera.PreviewCallback {

    private lateinit var surfaceView: SurfaceView
    private lateinit var btnBack: TextView
    private var camera: Camera? = null
    private var isScanned = false
    private var currentUserId: String = ""

    private val multiFormatReader = MultiFormatReader().apply {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }
        setHints(hints)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_scan_qrcode)

        currentUserId = intent.getStringExtra("userId") ?: ImTcpClient.userId

        surfaceView = findViewById(R.id.sv_camera_preview)
        btnBack = findViewById(R.id.btn_scan_back)
        btnBack.setOnClickListener { finish() }

        surfaceView.holder.addCallback(this)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        openCamera(holder)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        releaseCamera()
    }

    private fun openCamera(holder: SurfaceHolder) {
        try {
            camera = Camera.open()
            camera?.apply {
                setDisplayOrientation(90)
                setPreviewDisplay(holder)
                setPreviewCallback(this@ScanQrCodeActivity)
                startPreview()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "打开相机失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun releaseCamera() {
        try {
            camera?.setPreviewCallback(null)
            camera?.stopPreview()
            camera?.release()
        } catch (e: Exception) {}
        camera = null
    }

    override fun onPreviewFrame(data: ByteArray?, camera: Camera?) {
        if (isScanned || data == null || camera == null) return

        try {
            val parameters = camera.parameters
            val size = parameters.previewSize
            val width = size.width
            val height = size.height

            val source = PlanarYUVLuminanceSource(
                data, width, height, 0, 0, width, height, false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val result = multiFormatReader.decodeWithState(bitmap)

            if (result != null && result.text.isNotEmpty()) {
                isScanned = true
                runOnUiThread {
                    handleScanResult(result.text)
                }
            }
        } catch (e: Exception) {
            // 继续帧扫描
        } finally {
            multiFormatReader.reset()
        }
    }

    private fun handleScanResult(content: String) {
        if (content.startsWith("ginger://user")) {
            val uri = android.net.Uri.parse(content)
            val targetUserId = uri.getQueryParameter("id") ?: ""
            val rawName = uri.getQueryParameter("nickname") ?: targetUserId
            val nickname = try { URLDecoder.decode(rawName, "UTF-8") } catch (e: Exception) { rawName }

            AlertDialog.Builder(this)
                .setTitle("👤 识别到名片二维码")
                .setMessage("发现用户：$nickname ($targetUserId)")
                .setPositiveButton("查看详细资料") { _, _ ->
                    val intent = Intent(this, FriendProfileActivity::class.java).apply {
                        putExtra("currentUserId", currentUserId)
                        putExtra("friendId", targetUserId)
                        putExtra("friendNickname", nickname)
                    }
                    startActivity(intent)
                    finish()
                }
                .setNegativeButton("取消") { _, _ -> isScanned = false }
                .show()

        } else if (content.startsWith("ginger://group")) {
            val uri = android.net.Uri.parse(content)
            val targetGroupId = uri.getQueryParameter("id") ?: ""
            val rawGroupName = uri.getQueryParameter("name") ?: targetGroupId
            val groupName = try { URLDecoder.decode(rawGroupName, "UTF-8") } catch (e: Exception) { rawGroupName }

            AlertDialog.Builder(this)
                .setTitle("👥 识别到群聊二维码")
                .setMessage("群组：$groupName ($targetGroupId)")
                .setPositiveButton("加入群聊并进入") { _, _ ->
                    ApiClient.joinGroup(AppConfig.baseUrl, targetGroupId, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
                        override fun onSuccess(result: Map<String, Any>) {
                            runOnUiThread {
                                val intent = Intent(this@ScanQrCodeActivity, ChatActivity::class.java).apply {
                                    putExtra("userId", currentUserId)
                                    putExtra("chatType", 1)
                                    putExtra("targetId", targetGroupId)
                                    putExtra("title", groupName)
                                }
                                startActivity(intent)
                                finish()
                            }
                        }
                        override fun onError(errorMsg: String) {
                            runOnUiThread {
                                Toast.makeText(this@ScanQrCodeActivity, "入群失败: $errorMsg", Toast.LENGTH_SHORT).show()
                                finish()
                            }
                        }
                    })
                }
                .setNegativeButton("取消") { _, _ -> isScanned = false }
                .show()

        } else {
            AlertDialog.Builder(this)
                .setTitle("🔍 扫描结果")
                .setMessage(content)
                .setPositiveButton("确定") { _, _ -> finish() }
                .setNegativeButton("重试") { _, _ -> isScanned = false }
                .show()
        }
    }
}
