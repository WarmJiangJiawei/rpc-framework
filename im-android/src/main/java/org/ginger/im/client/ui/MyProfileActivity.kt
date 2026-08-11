package org.ginger.im.client.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import java.io.File
import java.io.FileOutputStream

/**
 * 微信 1:1 "个人信息/个人资料" 修改 Activity
 * 支持修改头像 (MinIO 本地上传/矢量头像)、昵称、个性签名与性别
 *
 * @author ginger
 */
class MyProfileActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnSave: TextView
    private lateinit var rowAvatar: View
    private lateinit var ivAvatar: ImageView
    private lateinit var tvAvatarEmoji: TextView
    private lateinit var tvUserId: TextView
    private lateinit var etNickname: EditText
    private lateinit var etSignature: EditText
    private lateinit var rgGender: RadioGroup
    private lateinit var rbMale: RadioButton
    private lateinit var rbFemale: RadioButton
    private lateinit var rbSecret: RadioButton

    private var currentUserId: String = ""
    private var currentAvatarUrl: String = ""

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            uploadAvatarToMinio(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_profile)

        currentUserId = intent.getStringExtra("userId") ?: ImTcpClient.userId

        btnBack = findViewById(R.id.btn_my_profile_back)
        btnSave = findViewById(R.id.btn_save_profile)
        rowAvatar = findViewById(R.id.row_profile_avatar)
        ivAvatar = findViewById(R.id.iv_profile_avatar)
        tvAvatarEmoji = findViewById(R.id.tv_profile_avatar_emoji)
        tvUserId = findViewById(R.id.tv_profile_user_id)
        etNickname = findViewById(R.id.et_profile_nickname)
        etSignature = findViewById(R.id.et_profile_signature)
        rgGender = findViewById(R.id.rg_gender)
        rbMale = findViewById(R.id.rb_gender_male)
        rbFemale = findViewById(R.id.rb_gender_female)
        rbSecret = findViewById(R.id.rb_gender_secret)

        tvUserId.text = currentUserId
        btnBack.setOnClickListener { finish() }

        rowAvatar.setOnClickListener {
            showAvatarSourceDialog()
        }

        btnSave.setOnClickListener {
            performSaveProfile()
        }

        loadProfile()
    }

    private fun loadProfile() {
        ApiClient.getUserInfo(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val nick = result["nickname"]?.toString() ?: currentUserId
                val avt = result["avatar"]?.toString() ?: ""
                val sig = result["signature"]?.toString() ?: ""
                val gdr = (result["gender"] as? Number)?.toInt() ?: 0

                runOnUiThread {
                    etNickname.setText(nick)
                    etSignature.setText(sig)
                    currentAvatarUrl = avt

                    when (gdr) {
                        1 -> rbMale.isChecked = true
                        2 -> rbFemale.isChecked = true
                        else -> rbSecret.isChecked = true
                    }

                    if (avt.startsWith("http")) {
                        ivAvatar.visibility = View.VISIBLE
                        tvAvatarEmoji.visibility = View.GONE
                        loadAvatarImage(avt)
                    } else {
                        ivAvatar.visibility = View.GONE
                        tvAvatarEmoji.visibility = View.VISIBLE
                    }
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@MyProfileActivity, "加载资料失败: $errorMsg", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun showAvatarSourceDialog() {
        val options = arrayOf("📁 相册选取上传 (直传 MinIO)", "🎲 生成默认矢量图形头像")
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("修改个人头像")
            .setItems(options) { _, which ->
                if (which == 0) {
                    pickImageLauncher.launch("image/*")
                } else {
                    currentAvatarUrl = "https://api.dicebear.com/7.x/identicon/svg?seed=$currentUserId"
                    ivAvatar.visibility = View.GONE
                    tvAvatarEmoji.visibility = View.VISIBLE
                    Toast.makeText(this, "已切换为默认矢量头像，请点击保存", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun uploadAvatarToMinio(uri: Uri) {
        Toast.makeText(this, "正在上传头像至 MinIO...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val inputStream = contentResolver.openInputStream(uri) ?: return@Thread
                val file = File(cacheDir, "temp_avatar_${System.currentTimeMillis()}.jpg")
                val outputStream = FileOutputStream(file)
                inputStream.copyTo(outputStream)
                inputStream.close()
                outputStream.close()

                ApiClient.uploadMediaFile(AppConfig.baseUrl, file, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        val uploadedUrl = result["url"]?.toString() ?: ""
                        runOnUiThread {
                            currentAvatarUrl = uploadedUrl
                            ivAvatar.visibility = View.VISIBLE
                            tvAvatarEmoji.visibility = View.GONE
                            loadAvatarImage(uploadedUrl)
                            Toast.makeText(this@MyProfileActivity, "头像已成功上传至 MinIO！", Toast.LENGTH_SHORT).show()
                        }
                    }

                    override fun onError(errorMsg: String) {
                        runOnUiThread {
                            Toast.makeText(this@MyProfileActivity, "上传失败: $errorMsg", Toast.LENGTH_SHORT).show()
                        }
                    }
                })
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this@MyProfileActivity, "文件读取失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun loadAvatarImage(url: String) {
        Thread {
            try {
                val stream = java.net.URL(url).openStream()
                val bmp = android.graphics.BitmapFactory.decodeStream(stream)
                if (bmp != null) {
                    runOnUiThread { ivAvatar.setImageBitmap(bmp) }
                }
            } catch (e: Exception) {}
        }.start()
    }

    private fun performSaveProfile() {
        val newNickname = etNickname.text.toString().trim()
        val newSignature = etSignature.text.toString().trim()

        val newGender = when {
            rbMale.isChecked -> 1
            rbFemale.isChecked -> 2
            else -> 0
        }

        if (newNickname.isEmpty()) {
            Toast.makeText(this, "名字/昵称不能为空", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, "正在保存资料...", Toast.LENGTH_SHORT).show()
        ApiClient.updateUserProfile(AppConfig.baseUrl, currentUserId, newNickname, currentAvatarUrl, newSignature, newGender, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                runOnUiThread {
                    Toast.makeText(this@MyProfileActivity, "个人资料修改成功！", Toast.LENGTH_SHORT).show()
                    setResult(RESULT_OK)
                    finish()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@MyProfileActivity, "修改失败: $errorMsg", Toast.LENGTH_LONG).show()
                }
            }
        })
    }
}
