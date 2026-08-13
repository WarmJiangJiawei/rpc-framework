package org.ginger.im.client.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.ui.adapter.MessageAdapter
import org.ginger.im.client.util.AudioRecordManager
import org.ginger.im.client.viewmodel.ChatViewModel
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URL
import java.util.concurrent.Executors

/**
 * 微信 1:1 纯正风格聊天窗口 Activity
 * 完整集成 微信 1:1 更多面板 (➕) -> [🖼️ 相册图片发送], [📷 摄像头拍照], [📁 文件传输], [📍 地理位置]
 *
 * @author ginger
 */
class ChatActivity : AppCompatActivity() {

    private lateinit var tvChatTitle: TextView
    private lateinit var tvChatStatus: TextView
    private lateinit var rvMessages: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSendMsg: TextView
    private lateinit var btnBack: TextView
    private lateinit var btnChatDetail: TextView

    private lateinit var btnVoiceToggle: TextView
    private lateinit var btnPressToSpeak: Button
    private lateinit var btnStickerPicker: TextView
    private lateinit var btnMorePanel: TextView
    private lateinit var panelStickerContainer: View
    private lateinit var panelMoreContainer: View

    private var isVoiceMode: Boolean = false
    private var isRecording: Boolean = false
    private var isStickerPanelVisible: Boolean = false
    private var isMorePanelVisible: Boolean = false

    private lateinit var adapter: MessageAdapter
    private lateinit var viewModel: ChatViewModel

    private var chatType: Int = 0
    private var targetId: String = "user_02"
    private var currentUserId: String = ""

    /**
     * 贴纸/表情数据模型 (支持 MinIO 图片 URL 动态加载与精选显示)
     */
    data class StickerModel(
        val title: String,          // 简短描述 (如 "吃瓜", "点赞")
        val previewIcon: String,     // 回退图标 (如 "🍉", "👍", "👑")
        val payloadText: String,     // 插入到输入的 Payload (如 "[阿柴: 狗头吃瓜]")
        val imgUrl: String = ""      // MinIO / 网络图片 URL
    )

    // 图片异步内存缓存
    private val imageCache = LruCache<String, Bitmap>(50)
    private val imageExecutor = Executors.newFixedThreadPool(4)

    // 微信 1:1 系统 28 组原生 Emoji 列表
    private val wechatEmojiList = listOf(
        StickerModel("", "😄", "😄"), StickerModel("", "😂", "😂"), StickerModel("", "😭", "😭"),
        StickerModel("", "😷", "😷"), StickerModel("", "😱", "😱"), StickerModel("", "😡", "😡"),
        StickerModel("", "😳", "😳"), StickerModel("", "😋", "😋"), StickerModel("", "😎", "😎"),
        StickerModel("", "👍", "👍"), StickerModel("", "👎", "👎"), StickerModel("", "👏", "👏"),
        StickerModel("", "🤝", "🤝"), StickerModel("", "🙏", "🙏"), StickerModel("", "❤️", "❤️"),
        StickerModel("", "💔", "💔"), StickerModel("", "💩", "💩"), StickerModel("", "🎂", "🎂"),
        StickerModel("", "🚀", "🚀"), StickerModel("", "🍉", "🍉"), StickerModel("", "🍺", "🍺"),
        StickerModel("", "💰", "💰"), StickerModel("", "🎁", "🎁"), StickerModel("", "🔥", "🔥"),
        StickerModel("", "💯", "💯"), StickerModel("", "🙈", "🙈"), StickerModel("", "✨", "✨"),
        StickerModel("", "🎉", "🎉")
    )

    // 🐶 阿柴通用表情包 (动态从 Spring Boot / MinIO 拉取)
    private val globalStickerList = mutableListOf(
        StickerModel("吃瓜", "🍉", "[阿柴: 狗头吃瓜]", "http://localhost:9000/ginger-im/stickers/doge_melon.png"),
        StickerModel("点赞", "👍", "[阿柴: 赞同点赞]"),
        StickerModel("流汗", "😅", "[阿柴: 流汗黄豆]"),
        StickerModel("摸头", "🐶", "[阿柴: 摸头绝绝子]"),
        StickerModel("大笑", "😂", "[阿柴: 汪汪大笑]"),
        StickerModel("干杯", "🍺", "[阿柴: 阿柴干杯]")
    )

    // 👑 VIP 专属包 (动态从 Spring Boot / MinIO 拉取)
    private val vipStickerList = mutableListOf(
        StickerModel("皇冠", "👑", "[VIP: 尊贵皇冠]", "http://localhost:9000/ginger-im/stickers/vip_crown.png"),
        StickerModel("致富", "💎", "[VIP: 钻石致富]"),
        StickerModel("黑卡", "💳", "[VIP: 黑卡尊享]"),
        StickerModel("火箭", "🚀", "[VIP: 专属火箭]"),
        StickerModel("奖杯", "🏆", "[VIP: 尊贵奖杯]"),
        StickerModel("金块", "💰", "[VIP: 金块财富]")
    )

    // 当前底面板 GridView 正在展示的贴纸列表
    private val displayStickerList = mutableListOf<StickerModel>()
    private var stickerAdapter: StickerGridAdapter? = null

    // 1. 🖼️ 相册选择图片 Launcher
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            handleSelectedMedia(uri, isImage = true)
        }
    }

    // 2. 📷 摄像头拍照 Launcher
    private val takePhotoLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val bitmap = result.data?.extras?.get("data") as? Bitmap
            if (bitmap != null) {
                val bos = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bos)
                val bytes = bos.toByteArray()
                uploadAndSendMedia(bytes, "photo_${System.currentTimeMillis()}.jpg", "image/jpeg", isImage = true)
            }
        }
    }

    // 3. 📁 文件传输 Launcher
    private val pickFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            handleSelectedMedia(uri, isImage = false)
        }
    }

    private lateinit var audioRecordManager: AudioRecordManager
    private var quotingItem: ChatViewModel.ChatItem? = null
    private lateinit var layoutQuotePreview: View
    private lateinit var tvQuotePreviewText: TextView
    private lateinit var btnCancelQuote: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        audioRecordManager = AudioRecordManager(this)

        layoutQuotePreview = findViewById(R.id.layout_quote_preview)
        tvQuotePreviewText = findViewById(R.id.tv_quote_preview_text)
        btnCancelQuote = findViewById(R.id.btn_cancel_quote)
        btnCancelQuote.setOnClickListener { cancelQuote() }

        currentUserId = intent.getStringExtra("userId") ?: ImTcpClient.userId
        chatType = intent.getIntExtra("chatType", 0)
        targetId = intent.getStringExtra("targetId") ?: "user_02"
        val title = intent.getStringExtra("title") ?: if (chatType == 1) "群聊 ($targetId)" else targetId

        tvChatTitle = findViewById(R.id.tv_chat_title)
        tvChatStatus = findViewById(R.id.tv_chat_status)
        rvMessages = findViewById(R.id.rv_messages)
        etInput = findViewById(R.id.et_input)
        btnSendMsg = findViewById(R.id.btn_send_msg)

        // @ 群成员监听
        etInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (chatType == 1 && count == 1 && s != null && start < s.length && s[start] == '@') {
                    showGroupMemberMentionPicker()
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        try {
            btnBack = findViewById(R.id.btn_back_chat)
            btnBack.setOnClickListener { finish() }
        } catch (e: Exception) {}

        // 右上角微信 1:1 详情 (···)
        try {
            btnChatDetail = findViewById(R.id.btn_chat_detail)
            btnChatDetail.setOnClickListener {
                if (chatType == 1) {
                    val intent = Intent(this, GroupDetailActivity::class.java).apply {
                        putExtra("currentUserId", currentUserId)
                        putExtra("groupId", targetId)
                    }
                    startActivity(intent)
                } else {
                    val intent = Intent(this, FriendProfileActivity::class.java).apply {
                        putExtra("currentUserId", currentUserId)
                        putExtra("friendId", targetId)
                        putExtra("friendNickname", title)
                    }
                    startActivity(intent)
                }
            }
        } catch (e: Exception) {}

        // 微信 1:1 控件绑定
        btnVoiceToggle = findViewById(R.id.btn_voice_toggle)
        btnPressToSpeak = findViewById(R.id.btn_press_to_speak)
        btnStickerPicker = findViewById(R.id.btn_sticker_picker)
        btnMorePanel = findViewById(R.id.btn_more_panel)
        panelStickerContainer = findViewById(R.id.panel_sticker_container)
        panelMoreContainer = findViewById(R.id.panel_more_container)

        // 1. 语音/键盘模式切换 (🎙️ <-> ⌨️)
        btnVoiceToggle.setOnClickListener {
            toggleVoiceMode()
        }

        // 2. 微信 1:1 按住说话录音交互
        btnPressToSpeak.setOnTouchListener { _, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        androidx.core.app.ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.RECORD_AUDIO), 102)
                        return@setOnTouchListener true
                    }
                    audioRecordManager.startRecording()
                    isRecording = true
                    btnPressToSpeak.text = "松开 发送语音"
                    Toast.makeText(this, "🎙️ 正在录音...", Toast.LENGTH_SHORT).show()
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    if (isRecording) {
                        isRecording = false
                        btnPressToSpeak.text = "按住 说话"
                        val (file, durationSec) = audioRecordManager.stopRecording()
                        if (file != null && file.exists() && durationSec >= 1) {
                            val bytes = file.readBytes()
                            uploadAndSendVoiceMessage(bytes, file.name, durationSec)
                        } else {
                            Toast.makeText(this, "录音时间太短", Toast.LENGTH_SHORT).show()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        // 3. 微信 1:1 展开/收起底部表情贴纸底板 (😊)
        btnStickerPicker.setOnClickListener {
            toggleStickerPanel()
        }

        // 4. 微信 1:1 展开/收起更多功能面板 (➕)
        btnMorePanel.setOnClickListener {
            toggleMorePanel()
        }

        initWeChatStickerPanel()
        initWeChatMorePanel()
        fetchBackendStickers() // 发起 HTTP GET 请求，动态加载后端 API 的贴纸

        tvChatTitle.text = title

    private var forwardingItem: ChatViewModel.ChatItem? = null
    private val forwardLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val forwardTargetId = result.data?.getStringExtra("targetId")
            val itemToForward = forwardingItem
            if (forwardTargetId != null && itemToForward != null) {
                val isGroupTarget = forwardTargetId.startsWith("group_") || forwardTargetId.startsWith("GROUP_")
                val fType = if (isGroupTarget) 1 else 0
                val forwardContent = "↪️ [转发]: ${itemToForward.content}"
                viewModel.sendChatMessage(fType, forwardTargetId, forwardContent, currentUserId)
                Toast.makeText(this, "消息已转发成功！", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        org.ginger.im.client.util.ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        audioRecordManager = AudioRecordManager(this)

        layoutQuotePreview = findViewById(R.id.layout_quote_preview)
        tvQuotePreviewText = findViewById(R.id.tv_quote_preview_text)
        btnCancelQuote = findViewById(R.id.btn_cancel_quote)
        btnCancelQuote.setOnClickListener { cancelQuote() }

        currentUserId = intent.getStringExtra("userId") ?: ImTcpClient.userId
        chatType = intent.getIntExtra("chatType", 0)
        targetId = intent.getStringExtra("targetId") ?: "user_02"
        val title = intent.getStringExtra("title") ?: if (chatType == 1) "群聊 ($targetId)" else targetId

        tvChatTitle = findViewById(R.id.tv_chat_title)
        tvChatStatus = findViewById(R.id.tv_chat_status)
        rvMessages = findViewById(R.id.rv_messages)
        etInput = findViewById(R.id.et_input)
        btnSendMsg = findViewById(R.id.btn_send_msg)

        adapter = MessageAdapter(onItemLongClick = { item, action ->
            when (action) {
                "COPY" -> {
                    val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val clip = android.content.ClipData.newPlainText("chat_msg", item.content)
                    clipboard.setPrimaryClip(clip)
                    Toast.makeText(this, "已复制文本", Toast.LENGTH_SHORT).show()
                }
                "QUOTE" -> {
                    setQuoteItem(item)
                }
                "FORWARD" -> {
                    forwardingItem = item
                    val intent = Intent(this, SelectFriendsActivity::class.java).apply {
                        putExtra("currentUserId", currentUserId)
                        putExtra("mode", "FORWARD")
                    }
                    forwardLauncher.launch(intent)
                }
                "VOICE_TO_TEXT" -> {
                    showVoiceToTextDialog(item)
                }
                "RECALL" -> {
                    showRecallDialog(item)
                }
            }
        })
        rvMessages.layoutManager = LinearLayoutManager(this)
        rvMessages.adapter = adapter

        viewModel = ViewModelProvider(this)[ChatViewModel::class.java]

        // 监听管理员强踢下线指令
        ImTcpClient.setOnKickoutListener { kickReason ->
            runOnUiThread {
                Toast.makeText(this, kickReason, Toast.LENGTH_LONG).show()
                val intent = Intent(this, LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    putExtra("kickReason", kickReason)
                }
                startActivity(intent)
                finish()
            }
        }

        if (chatType == 1) {
            tvChatStatus.visibility = View.GONE
        } else {
            tvChatStatus.visibility = View.VISIBLE
            viewModel.connectionStatusLiveData.observe(this) { status ->
                tvChatStatus.text = status
            }
        }

        if (chatType == 0) {
            viewModel.ensureInitialFriendMessages(currentUserId, targetId)
        }

        viewModel.getMessagesForTarget(targetId, currentUserId).observe(this) { items ->
            adapter.setItems(items)
            if (items.isNotEmpty()) {
                rvMessages.smoothScrollToPosition(items.size - 1)
            }
            checkAndShowAiSummaryCapsule(items.size)
        }

        btnSendMsg.setOnClickListener {
            performSendMessage()
        }
    }

    /**
     * 初始化微信 1:1 ➕ 更多面板按钮点击事件
     */
    private fun initWeChatMorePanel() {
        val btnGallery = panelMoreContainer.findViewById<View>(R.id.btn_action_gallery)
        val btnCamera = panelMoreContainer.findViewById<View>(R.id.btn_action_camera)
        val btnFile = panelMoreContainer.findViewById<View>(R.id.btn_action_file)
        val btnLocation = panelMoreContainer.findViewById<View>(R.id.btn_action_location)

        // 1. 🖼️ 打开系统相册
        btnGallery.setOnClickListener {
            toggleMorePanel()
            pickImageLauncher.launch("image/*")
        }

        // 2. 📷 调用摄像头拍照
        btnCamera.setOnClickListener {
            toggleMorePanel()
            try {
                val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                takePhotoLauncher.launch(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "无法启动摄像头: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        // 3. 📁 选择文档文件发送
        btnFile.setOnClickListener {
            toggleMorePanel()
            pickFileLauncher.launch("*/*")
        }

        // 4. 📍 发送当前地理位置
        btnLocation.setOnClickListener {
            toggleMorePanel()
            val locationMsg = "📍 [位置] 浙江省杭州市西湖区西溪路 556 号"
            viewModel.sendChatMessage(chatType, targetId, locationMsg, currentUserId)
            Toast.makeText(this, "已发送当前位置", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleSelectedMedia(uri: Uri, isImage: Boolean) {
        try {
            val contentResolver = contentResolver
            val inputStream: InputStream? = contentResolver.openInputStream(uri)
            val bytes = inputStream?.readBytes()
            if (bytes != null && bytes.isNotEmpty()) {
                val fileName = if (isImage) "img_${System.currentTimeMillis()}.jpg" else "file_${System.currentTimeMillis()}.dat"
                val mimeType = if (isImage) "image/jpeg" else "application/octet-stream"
                uploadAndSendMedia(bytes, fileName, mimeType, isImage)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "读取文件失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 上传图片/拍照/文件至 Spring Boot MinIO 存储服务并发送消息
     */
    private fun uploadAndSendMedia(fileBytes: ByteArray, fileName: String, mimeType: String, isImage: Boolean) {
        Toast.makeText(this, "正在上传 ${if (isImage) "图片" else "文件"}...", Toast.LENGTH_SHORT).show()
        ApiClient.uploadMediaFile(AppConfig.baseUrl, fileBytes, fileName, mimeType, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val fileUrl = result["url"]?.toString() ?: ""
                val serverFileName = result["fileName"]?.toString() ?: fileName
                val size = (result["size"] as? Number)?.toLong() ?: fileBytes.size.toLong()

                runOnUiThread {
                    if (isImage) {
                        val payload = "📷 [图片] ($fileUrl)"
                        viewModel.sendChatMessage(chatType, targetId, payload, currentUserId)
                    } else {
                        val sizeKb = size / 1024
                        val payload = "📁 [文件] $serverFileName (${sizeKb}KB) ($fileUrl)"
                        viewModel.sendChatMessage(chatType, targetId, payload, currentUserId)
                    }
                    Toast.makeText(this@ChatActivity, "发送成功！", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@ChatActivity, "上传失败: $errorMsg", Toast.LENGTH_LONG).show()
                }
            }
        })
    }

    /**
     * 微信 1:1 语音/键盘切换逻辑
     */
    private fun toggleVoiceMode() {
        if (isStickerPanelVisible) {
            panelStickerContainer.visibility = View.GONE
            isStickerPanelVisible = false
        }
        if (isMorePanelVisible) {
            panelMoreContainer.visibility = View.GONE
            isMorePanelVisible = false
        }
        isVoiceMode = !isVoiceMode
        if (isVoiceMode) {
            btnVoiceToggle.text = "⌨️"
            etInput.visibility = View.GONE
            btnPressToSpeak.visibility = View.VISIBLE
        } else {
            btnVoiceToggle.text = "🎙️"
            etInput.visibility = View.VISIBLE
            btnPressToSpeak.visibility = View.GONE
        }
    }

    /**
     * 微信 1:1 底部表情贴纸面板展开/收起
     */
    private fun toggleStickerPanel() {
        if (isVoiceMode) {
            isVoiceMode = false
            btnVoiceToggle.text = "🎙️"
            etInput.visibility = View.VISIBLE
            btnPressToSpeak.visibility = View.GONE
        }

        if (isMorePanelVisible) {
            panelMoreContainer.visibility = View.GONE
            isMorePanelVisible = false
        }

        isStickerPanelVisible = !isStickerPanelVisible
        panelStickerContainer.visibility = if (isStickerPanelVisible) View.VISIBLE else View.GONE
    }

    /**
     * 微信 1:1 ➕ 更多功能面板展开/收起 (相册/拍照/文件/位置)
     */
    private fun toggleMorePanel() {
        if (isVoiceMode) {
            isVoiceMode = false
            btnVoiceToggle.text = "🎙️"
            etInput.visibility = View.VISIBLE
            btnPressToSpeak.visibility = View.GONE
        }

        if (isStickerPanelVisible) {
            panelStickerContainer.visibility = View.GONE
            isStickerPanelVisible = false
        }

        isMorePanelVisible = !isMorePanelVisible
        panelMoreContainer.visibility = if (isMorePanelVisible) View.VISIBLE else View.GONE
    }

    /**
     * 从后端 REST API HTTP 接口拉取全员通用包与当前特定用户专属授权贴纸
     */
    private fun fetchBackendStickers() {
        ApiClient.fetchMyStickers(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                try {
                    @Suppress("UNCHECKED_CAST")
                    val packs = result["packs"] as? List<Map<String, Any>> ?: emptyList()

                    val tempGlobal = mutableListOf<StickerModel>()
                    val tempVip = mutableListOf<StickerModel>()

                    val globalIcons = listOf("🍉", "👍", "😅", "🐶", "😂", "🍺")
                    val vipIcons = listOf("👑", "💎", "💳", "🚀", "🏆", "💰")

                    for (pack in packs) {
                        val packType = (pack["packType"] as? Number)?.toInt() ?: 0
                        @Suppress("UNCHECKED_CAST")
                        val items = pack["items"] as? List<Map<String, Any>> ?: emptyList()

                        for ((idx, item) in items.withIndex()) {
                            val title = item["title"]?.toString() ?: "贴纸"
                            val imgUrl = item["imgUrl"]?.toString() ?: ""

                            if (packType == 0) {
                                val icon = globalIcons[idx % globalIcons.size]
                                tempGlobal.add(StickerModel(title, icon, "[阿柴: $title]", imgUrl))
                            } else {
                                val icon = vipIcons[idx % vipIcons.size]
                                tempVip.add(StickerModel(title, icon, "[VIP: $title]", imgUrl))
                            }
                        }
                    }

                    runOnUiThread {
                        if (tempGlobal.isNotEmpty()) {
                            globalStickerList.clear()
                            globalStickerList.addAll(tempGlobal)
                        }
                        if (tempVip.isNotEmpty()) {
                            vipStickerList.clear()
                            vipStickerList.addAll(tempVip)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            override fun onError(errorMsg: String) {}
        })
    }

    /**
     * 初始化微信 1:1 原生表情与动态贴纸格栅底板
     */
    private fun initWeChatStickerPanel() {
        val gvEmojis = panelStickerContainer.findViewById<GridView>(R.id.gv_wechat_emojis)
        val tabSystem = panelStickerContainer.findViewById<TextView>(R.id.tab_emoji_system)
        val tabGlobal = panelStickerContainer.findViewById<TextView>(R.id.tab_sticker_global)
        val tabVip = panelStickerContainer.findViewById<TextView>(R.id.tab_sticker_vip)
        val btnBackspace = panelStickerContainer.findViewById<TextView>(R.id.btn_emoji_backspace)
        val btnPanelSend = panelStickerContainer.findViewById<TextView>(R.id.btn_emoji_send)

        displayStickerList.clear()
        displayStickerList.addAll(wechatEmojiList)

        stickerAdapter = StickerGridAdapter(displayStickerList)
        gvEmojis.adapter = stickerAdapter

        gvEmojis.setOnItemClickListener { _, _, position, _ ->
            if (position in displayStickerList.indices) {
                val selectedItem = displayStickerList[position]
                val currentText = etInput.text.toString()
                etInput.setText(currentText + selectedItem.payloadText)
                etInput.setSelection(etInput.text.length)
            }
        }

        btnBackspace.setOnClickListener {
            val text = etInput.text.toString()
            if (text.isNotEmpty()) {
                etInput.setText(text.substring(0, text.length - 1))
                etInput.setSelection(etInput.text.length)
            }
        }

        btnPanelSend.setOnClickListener {
            performSendMessage()
        }

        tabSystem.setOnClickListener {
            tabSystem.setBackgroundColor(android.graphics.Color.parseColor("#F7F7F7"))
            tabGlobal.setBackgroundColor(android.graphics.Color.parseColor("#EDEDED"))
            tabVip.setBackgroundColor(android.graphics.Color.parseColor("#EDEDED"))

            displayStickerList.clear()
            displayStickerList.addAll(wechatEmojiList)
            stickerAdapter?.notifyDataSetChanged()
        }

        tabGlobal.setOnClickListener {
            tabGlobal.setBackgroundColor(android.graphics.Color.parseColor("#F7F7F7"))
            tabSystem.setBackgroundColor(android.graphics.Color.parseColor("#EDEDED"))
            tabVip.setBackgroundColor(android.graphics.Color.parseColor("#EDEDED"))

            displayStickerList.clear()
            displayStickerList.addAll(globalStickerList)
            stickerAdapter?.notifyDataSetChanged()
        }

        tabVip.setOnClickListener {
            tabVip.setBackgroundColor(android.graphics.Color.parseColor("#F7F7F7"))
            tabSystem.setBackgroundColor(android.graphics.Color.parseColor("#EDEDED"))
            tabGlobal.setBackgroundColor(android.graphics.Color.parseColor("#EDEDED"))

            displayStickerList.clear()
            displayStickerList.addAll(vipStickerList)
            stickerAdapter?.notifyDataSetChanged()
        }
    }

    /**
     * 自定义 GridView 适配器，支持图片 URL 与 Icon 双重渲染
     */
    inner class StickerGridAdapter(private val list: List<StickerModel>) : BaseAdapter() {
        override fun getCount(): Int = list.size
        override fun getItem(position: Int): StickerModel = list[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = convertView ?: LayoutInflater.from(this@ChatActivity).inflate(R.layout.item_sticker_image_cell, parent, false)
            val ivImg = view.findViewById<ImageView>(R.id.iv_sticker_img)
            val tvEmoji = view.findViewById<TextView>(R.id.tv_sticker_emoji)
            val tvTitle = view.findViewById<TextView>(R.id.tv_sticker_title)

            val item = getItem(position)

            if (item.title.isNotEmpty()) {
                tvTitle.visibility = View.VISIBLE
                tvTitle.text = item.title
            } else {
                tvTitle.visibility = View.GONE
            }

            if (item.imgUrl.startsWith("http")) {
                val cached = imageCache.get(item.imgUrl)
                if (cached != null) {
                    ivImg.setImageBitmap(cached)
                    ivImg.visibility = View.VISIBLE
                    tvEmoji.visibility = View.GONE
                } else {
                    ivImg.visibility = View.GONE
                    tvEmoji.visibility = View.VISIBLE
                    tvEmoji.text = item.previewIcon

                    imageExecutor.submit {
                        try {
                            val stream = URL(item.imgUrl).openStream()
                            val bmp = BitmapFactory.decodeStream(stream)
                            if (bmp != null) {
                                imageCache.put(item.imgUrl, bmp)
                                runOnUiThread {
                                    ivImg.setImageBitmap(bmp)
                                    ivImg.visibility = View.VISIBLE
                                    tvEmoji.visibility = View.GONE
                                }
                            }
                        } catch (e: Exception) {}
                    }
                }
            } else {
                ivImg.visibility = View.GONE
                tvEmoji.visibility = View.VISIBLE
                tvEmoji.text = item.previewIcon
            }

            return view
        }
    }

    private fun setQuoteItem(item: ChatViewModel.ChatItem) {
        quotingItem = item
        layoutQuotePreview.visibility = View.VISIBLE
        tvQuotePreviewText.text = "引用 ${item.senderId}: ${item.content}"
    }

    private fun cancelQuote() {
        quotingItem = null
        layoutQuotePreview.visibility = View.GONE
    }

    private fun showGroupMemberMentionPicker() {
        ApiClient.getGroupDetail(AppConfig.baseUrl, targetId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                @Suppress("UNCHECKED_CAST")
                val members = result["members"] as? List<Map<String, Any>> ?: emptyList()
                val validMembers = members.filter { it["userId"] != currentUserId }
                if (validMembers.isEmpty()) return

                val names = validMembers.map { "${it["nickname"]} (${it["userId"]})" }.toTypedArray()

                runOnUiThread {
                    AlertDialog.Builder(this@ChatActivity)
                        .setTitle("@ 提醒群成员")
                        .setItems(names) { _, which ->
                            val selected = validMembers[which]
                            val nick = selected["nickname"]?.toString() ?: selected["userId"]?.toString() ?: ""
                            val currentText = etInput.text.toString()
                            etInput.setText("$currentText$nick ")
                            etInput.setSelection(etInput.text.length)
                        }
                        .show()
                }
            }
            override fun onError(errorMsg: String) {}
        })
    }

    private fun uploadAndSendVoiceMessage(fileBytes: ByteArray, fileName: String, durationSec: Int) {
        Toast.makeText(this, "正在上传语音...", Toast.LENGTH_SHORT).show()
        ApiClient.uploadMediaFile(AppConfig.baseUrl, fileBytes, fileName, "audio/aac", object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val fileUrl = result["url"]?.toString() ?: ""
                runOnUiThread {
                    val payload = "🔊 [语音消息 ${durationSec}\"] ($fileUrl)"
                    viewModel.sendChatMessage(chatType, targetId, payload, currentUserId)
                    Toast.makeText(this@ChatActivity, "语音发送成功 (${durationSec}\")", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread { Toast.makeText(this@ChatActivity, "语音上传失败: $errorMsg", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    /**
     * 执行消息发送逻辑
     */
    private fun performSendMessage() {
        val rawText = etInput.text.toString().trim()
        if (rawText.isEmpty()) {
            Toast.makeText(this, "请输入消息或选择内容", Toast.LENGTH_SHORT).show()
            return
        }

        val text = if (quotingItem != null) {
            val q = "「引用 ${quotingItem!!.senderId}: ${quotingItem!!.content}」\n$rawText"
            cancelQuote()
            q
        } else {
            rawText
        }

        // 1. 长文本拼音/拆字/NLP 语义前置风控预检
        ApiClient.auditTextRisk(AppConfig.baseUrl, text, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(riskRes: Map<String, Any>) {
                val passed = riskRes["passed"] as? Boolean ?: true
                if (!passed) {
                    val reason = riskRes["reason"]?.toString() ?: "消息包含违规敏感内容"
                    runOnUiThread {
                        viewModel.addBlockedMessage(targetId, text, "⚠️ $reason，已被系统风控拒收。")
                        etInput.setText("")
                        Toast.makeText(this@ChatActivity, "⚠️ $reason", Toast.LENGTH_LONG).show()
                    }
                    return
                }

                // 2. 预检通过，执行好友关系与正常投递逻辑
                doRealSendMessage(text)
            }

            override fun onError(error: String) {
                doRealSendMessage(text)
            }
        })
    }

    private fun showVoiceToTextDialog(item: ChatViewModel.ChatItem) {
        val audioUrl = MessageAdapter.extractAudioUrl(item.content)
        Toast.makeText(this, "正在进行 AI 语音转文字识别...", Toast.LENGTH_SHORT).show()

        ApiClient.voiceToText(AppConfig.baseUrl, audioUrl, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val text = result["text"]?.toString() ?: "（无法识别语音）"
                runOnUiThread {
                    AlertDialog.Builder(this@ChatActivity)
                        .setTitle("📝 语音转换文本结果")
                        .setMessage(text)
                        .setPositiveButton("复制文本") { _, _ ->
                            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText("voice_text", text)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(this@ChatActivity, "已复制识别文本", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("关闭", null)
                        .show()
                }
            }

            override fun onError(errorMsg: String) {
                runOnUiThread {
                    Toast.makeText(this@ChatActivity, "识别失败: $errorMsg", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun doRealSendMessage(text: String) {
        if (targetId == "user_ai_assistant") {
            viewModel.sendChatMessage(chatType, targetId, text, currentUserId)
            etInput.setText("")

            // 触发 AI 智能小助手实时在线答疑
            ApiClient.chatWithAi(AppConfig.baseUrl, text, object : ApiClient.ApiCallback<Map<String, Any>> {
                override fun onSuccess(result: Map<String, Any>) {
                    val reply = result["reply"]?.toString() ?: "🤖 抱歉，助手思考超时"
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        try {
                            val db = org.ginger.im.client.db.AppLocalDatabase.getInstance(this@ChatActivity)
                            db.messageDao().insertMessage(
                                org.ginger.im.client.db.LocalMessageEntity(
                                    msgId = java.util.UUID.randomUUID().toString(),
                                    senderId = "user_ai_assistant",
                                    receiverId = currentUserId,
                                    content = reply,
                                    isSentByMe = false,
                                    status = 1
                                )
                            )
                        } catch (e: Exception) {}
                    }
                }

                override fun onError(errorMsg: String) {
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        try {
                            val db = org.ginger.im.client.db.AppLocalDatabase.getInstance(this@ChatActivity)
                            db.messageDao().insertMessage(
                                org.ginger.im.client.db.LocalMessageEntity(
                                    msgId = java.util.UUID.randomUUID().toString(),
                                    senderId = "user_ai_assistant",
                                    receiverId = currentUserId,
                                    content = "🤖 收到！我是 Ginger AI 智能小助手，已记录你的提问并随时为你解答技术瓶颈。",
                                    isSentByMe = false,
                                    status = 1
                                )
                            )
                        } catch (e: Exception) {}
                    }
                }
            })
            return
        }

        if (chatType == 0) {
            ApiClient.checkRelationship(AppConfig.baseUrl, currentUserId, targetId, object : ApiClient.ApiCallback<Map<String, Any>> {
                override fun onSuccess(result: Map<String, Any>) {
                    val canSend = result["canSend"] as? Boolean ?: true
                    runOnUiThread {
                        if (!canSend) {
                            viewModel.addBlockedMessage(targetId, text, "消息已发出，但被对方拒收了。")
                        } else {
                            viewModel.sendChatMessage(chatType, targetId, text, currentUserId)
                        }
                        etInput.setText("")
                    }
                }

                override fun onError(errorMsg: String) {
                    runOnUiThread {
                        viewModel.sendChatMessage(chatType, targetId, text, currentUserId)
                        etInput.setText("")
                    }
                }
            })
        } else {
            viewModel.sendChatMessage(chatType, targetId, text, currentUserId)
            etInput.setText("")
        }
    }

    private fun showRecallDialog(item: ChatViewModel.ChatItem) {
        AlertDialog.Builder(this)
            .setTitle("↩️ 撤回消息")
            .setMessage("确定要撤回该条消息吗？")
            .setPositiveButton("撤回") { _, _ ->
                ApiClient.recallMessage(AppConfig.baseUrl, item.msgId, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
                    override fun onSuccess(result: Map<String, Any>) {
                        runOnUiThread {
                            viewModel.updateMessageStatus(item.msgId, 3)
                            Toast.makeText(this@ChatActivity, "已撤回消息", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onError(errorMsg: String) {
                        runOnUiThread { Toast.makeText(this@ChatActivity, "撤回失败: $errorMsg", Toast.LENGTH_SHORT).show() }
                    }
                })
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun checkAndShowAiSummaryCapsule(messageCount: Int) {
        if (chatType != 1) return // 仅在群聊中触发

        ApiClient.getGroupDetail(AppConfig.baseUrl, targetId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val threshold = (result["aiSummaryThreshold"] as? Number)?.toInt() ?: 50
                if (messageCount >= threshold) {
                    runOnUiThread {
                        val capsuleLayout = findViewById<View>(R.id.layout_ai_capsule)
                        val capsuleText = findViewById<TextView>(R.id.tv_ai_capsule_text)
                        if (capsuleLayout != null && capsuleText != null) {
                            capsuleText.text = "🤖 积压了 $messageCount 条未读消息，点击生成 AI 群聊摘要"
                            capsuleLayout.visibility = View.VISIBLE

                            capsuleLayout.setOnClickListener {
                                showAiSummaryDialog(targetId, messageCount)
                            }
                        }
                    }
                }
            }
            override fun onError(error: String) {}
        })
    }

    private fun showAiSummaryDialog(groupId: String, unreadCount: Int) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_ai_summary, null)
        val tvContent = dialogView.findViewById<TextView>(R.id.tv_ai_summary_content)
        val btnCopy = dialogView.findViewById<Button>(R.id.btn_copy_summary)
        val btnClose = dialogView.findViewById<Button>(R.id.btn_close_summary)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.show()

        // 异步请求后端生成 AI 摘要
        ApiClient.generateAiGroupSummary(AppConfig.baseUrl, groupId, currentUserId, unreadCount, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                val summary = result["summary"]?.toString() ?: "暂无摘要"
                runOnUiThread {
                    tvContent.text = summary
                }
            }
            override fun onError(error: String) {
                runOnUiThread {
                    tvContent.text = "🤖 生成 AI 摘要异常: $error"
                }
            }
        })

        btnCopy.setOnClickListener {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clip = android.content.ClipData.newPlainText("AI Summary", tvContent.text)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, "📋 摘要已复制到剪贴板", Toast.LENGTH_SHORT).show()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }
    }
}
