package org.ginger.im.client.ui.adapter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.util.AudioPlayManager
import org.ginger.im.client.viewmodel.ChatViewModel.ChatItem
import java.net.URL
import java.util.concurrent.Executors

/**
 * 微信 1:1 商业级实时聊天气泡 RecyclerView 适配器
 * 支持直接渲染全尺寸图片气泡 (`ImageView`)、语音播放、撤回及拒收提醒
 *
 * @author ginger
 */
class MessageAdapter(
    private val onItemLongClick: ((ChatItem, action: String) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var items: List<ChatItem> = emptyList()

    // 聊天网络图片 LruCache 内存缓存与线程池
    companion object {
        private const val TYPE_SENT = 1
        private const val TYPE_RECEIVED = 2

        val imageCache = LruCache<String, Bitmap>(50)
        val imageExecutor = Executors.newFixedThreadPool(4)

        fun isImageMessage(content: String): Boolean {
            return content.startsWith("📷 [图片]") || content.contains("[图片]") ||
                    (content.contains("http") && (content.endsWith(".jpg") || content.endsWith(".png") || content.endsWith(".jpeg") || content.endsWith(".gif")))
        }

        fun extractImageUrl(raw: String): String {
            if (raw.startsWith("http")) return raw
            if (raw.contains("http")) {
                val start = raw.indexOf("http")
                var end = raw.indexOf(")", start)
                if (end == -1) end = raw.indexOf(" ", start)
                if (end == -1) end = raw.length
                return raw.substring(start, end).trim()
            }
            return ""
        }

        fun formatMessageContent(raw: String): String {
            if (raw.startsWith("{") && raw.contains("\"voiceUrl\"")) {
                return "🔊 [语音消息 3\"]"
            }
            if (raw.startsWith("📁 [文件]") || raw.contains("[文件]")) {
                return raw.replace("(http", "\n(链接: http")
            }
            return raw
        }

        fun extractAudioUrl(raw: String): String {
            return extractImageUrl(raw)
        }

        fun showActionMenu(context: android.content.Context, item: ChatItem, onItemLongClick: ((ChatItem, String) -> Unit)?) {
            val options = mutableListOf("📋 复制文本", "💬 引用回复", "↪️ 转发消息")
            if (item.content.contains("[语音消息") || item.content.contains(".m4a") || item.content.contains("audio")) {
                options.add("📝 语音转文字")
            }
            if (item.isSentByMe && item.status != 3) {
                options.add("↩️ 撤回消息")
            }
            AlertDialog.Builder(context)
                .setItems(options.toTypedArray()) { _, which ->
                    when (options[which]) {
                        "📋 复制文本" -> onItemLongClick?.invoke(item, "COPY")
                        "💬 引用回复" -> onItemLongClick?.invoke(item, "QUOTE")
                        "↪️ 转发消息" -> onItemLongClick?.invoke(item, "FORWARD")
                        "📝 语音转文字" -> onItemLongClick?.invoke(item, "VOICE_TO_TEXT")
                        "↩️ 撤回消息" -> onItemLongClick?.invoke(item, "RECALL")
                    }
                }
                .show()
        }
    }

    fun setItems(newItems: List<ChatItem>) {
        this.items = newItems
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return if (items[position].isSentByMe) TYPE_SENT else TYPE_RECEIVED
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_SENT) {
            val view = inflater.inflate(R.layout.item_msg_sent, parent, false)
            SentViewHolder(view, onItemLongClick)
        } else {
            val view = inflater.inflate(R.layout.item_msg_received, parent, false)
            ReceivedViewHolder(view, onItemLongClick)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        when (holder) {
            is SentViewHolder -> holder.bind(item)
            is ReceivedViewHolder -> holder.bind(item)
        }
    }

    override fun getItemCount(): Int = items.size

    class SentViewHolder(
        itemView: View,
        private val onItemLongClick: ((ChatItem, String) -> Unit)?
    ) : RecyclerView.ViewHolder(itemView) {
        private val tvContent: TextView = itemView.findViewById(R.id.tv_sent_content)
        private val ivImage: ImageView = itemView.findViewById(R.id.iv_sent_image)
        private val tvStatus: TextView = itemView.findViewById(R.id.tv_sent_status)
        private val tvBlockedIc: TextView = itemView.findViewById(R.id.tv_blocked_ic)
        private val tvBlockedTip: TextView = itemView.findViewById(R.id.tv_blocked_tip)

        fun bind(item: ChatItem) {
            if (item.status == 3) { // 3 代表已撤回
                tvContent.visibility = View.GONE
                ivImage.visibility = View.GONE
                tvStatus.visibility = View.GONE
                tvBlockedIc.visibility = View.GONE
                tvBlockedTip.visibility = View.VISIBLE
                tvBlockedTip.text = "你撤回了一条消息"
            } else if (item.status == 2) { // 2 代表被拒收
                tvContent.visibility = View.VISIBLE
                ivImage.visibility = View.GONE
                tvContent.text = item.content
                tvStatus.visibility = View.GONE
                tvBlockedIc.visibility = View.VISIBLE
                tvBlockedTip.visibility = View.VISIBLE
                tvBlockedTip.text = "消息已发出，但被对方拒收了。"
            } else {
                tvBlockedIc.visibility = View.GONE
                tvBlockedTip.visibility = View.GONE
                tvStatus.visibility = View.VISIBLE
                tvStatus.text = when {
                    item.status == 0 -> "发送中..."
                    item.isRead -> "已读"
                    item.status == 1 -> "已送达"
                    else -> ""
                }


                if (isImageMessage(item.content)) {
                    tvContent.visibility = View.GONE
                    ivImage.visibility = View.VISIBLE

                    val imageUrl = extractImageUrl(item.content)
                    loadImageToView(imageUrl, ivImage)

                    ivImage.setOnClickListener {
                        showFullScreenImagePreview(itemView.context, imageUrl)
                    }
                } else {
                    tvContent.visibility = View.VISIBLE
                    ivImage.visibility = View.GONE
                    tvContent.text = formatMessageContent(item.content)

                    if (item.content.contains("[语音消息") || item.content.contains("http") && item.content.contains(".m4a")) {
                        tvContent.setOnClickListener {
                            val audioUrl = extractAudioUrl(item.content)
                            if (audioUrl.isNotEmpty()) {
                                tvContent.text = "🔊 播放中..."
                                AudioPlayManager.playAudio(audioUrl) {
                                    tvContent.text = formatMessageContent(item.content)
                                }
                            }
                        }
                    } else {
                        tvContent.setOnClickListener(null)
                    }
                }
            }

            itemView.setOnLongClickListener {
                MessageAdapter.showActionMenu(itemView.context, item, onItemLongClick)
                true
            }
        }
    }

    class ReceivedViewHolder(
        itemView: View,
        private val onItemLongClick: ((ChatItem, String) -> Unit)?
    ) : RecyclerView.ViewHolder(itemView) {
        private val tvSender: TextView = itemView.findViewById(R.id.tv_received_sender)
        private val tvContent: TextView = itemView.findViewById(R.id.tv_received_content)
        private val ivImage: ImageView = itemView.findViewById(R.id.iv_received_image)

        fun bind(item: ChatItem) {
            tvSender.text = item.senderId
            if (item.status == 3) {
                tvContent.visibility = View.VISIBLE
                ivImage.visibility = View.GONE
                tvContent.text = "对方撤回了一条消息"
                tvContent.setOnClickListener(null)
            } else {
                if (isImageMessage(item.content)) {
                    tvContent.visibility = View.GONE
                    ivImage.visibility = View.VISIBLE

                    val imageUrl = extractImageUrl(item.content)
                    loadImageToView(imageUrl, ivImage)

                    ivImage.setOnClickListener {
                        showFullScreenImagePreview(itemView.context, imageUrl)
                    }
                } else {
                    tvContent.visibility = View.VISIBLE
                    ivImage.visibility = View.GONE
                    tvContent.text = formatMessageContent(item.content)

                    if (item.content.contains("[语音消息") || item.content.contains("http") && item.content.contains(".m4a")) {
                        tvContent.setOnClickListener {
                            val audioUrl = extractAudioUrl(item.content)
                            if (audioUrl.isNotEmpty()) {
                                tvContent.text = "🔊 播放中..."
                                AudioPlayManager.playAudio(audioUrl) {
                                    tvContent.text = formatMessageContent(item.content)
                                }
                            }
                        }
                    } else {
                        tvContent.setOnClickListener(null)
                    }
                }
            }

            itemView.setOnLongClickListener {
                MessageAdapter.showActionMenu(itemView.context, item, onItemLongClick)
                true
            }
        }
    }
}

/**
 * 异步加载网络/MinIO 图片到 ImageView 并加入内存缓存
 */
private fun loadImageToView(imageUrl: String, imageView: ImageView) {
    if (imageUrl.isEmpty()) return

    val cached = MessageAdapter.imageCache.get(imageUrl)
    if (cached != null) {
        imageView.setImageBitmap(cached)
        return
    }

    // 设置默认占位
    imageView.setImageResource(android.R.drawable.ic_menu_gallery)

    MessageAdapter.imageExecutor.submit {
        try {
            val stream = URL(imageUrl).openStream()
            val bmp = BitmapFactory.decodeStream(stream)
            if (bmp != null) {
                MessageAdapter.imageCache.put(imageUrl, bmp)
                imageView.post {
                    imageView.setImageBitmap(bmp)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

/**
 * 点击查看大图的全屏弹窗
 */
private fun showFullScreenImagePreview(context: android.content.Context, imageUrl: String) {
    val dialog = AlertDialog.Builder(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen).create()
    val iv = ImageView(context)
    iv.scaleType = ImageView.ScaleType.FIT_CENTER
    iv.setOnClickListener { dialog.dismiss() }

    loadImageToView(imageUrl, iv)
    dialog.setView(iv)
    dialog.show()
}
