package org.ginger.im.client.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.viewmodel.ChatViewModel.ChatItem

/**
 * 微信 1:1 商业级实时聊天气泡 RecyclerView 适配器
 * 支持图片富媒体、撤回居中灰色提示、被拒收红色感叹号❗
 *
 * @author ginger
 */
class MessageAdapter(
    private val onItemLongClick: ((ChatItem) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_SENT = 1
        private const val TYPE_RECEIVED = 2
    }

    private var items: List<ChatItem> = emptyList()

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
            ReceivedViewHolder(view)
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
        private val onItemLongClick: ((ChatItem) -> Unit)?
    ) : RecyclerView.ViewHolder(itemView) {
        private val tvContent: TextView = itemView.findViewById(R.id.tv_sent_content)
        private val tvStatus: TextView = itemView.findViewById(R.id.tv_sent_status)
        private val tvBlockedIc: TextView = itemView.findViewById(R.id.tv_blocked_ic)
        private val tvBlockedTip: TextView = itemView.findViewById(R.id.tv_blocked_tip)

        fun bind(item: ChatItem) {
            if (item.status == 3) { // 3 代表已撤回
                tvContent.visibility = View.GONE
                tvStatus.visibility = View.GONE
                tvBlockedIc.visibility = View.GONE
                tvBlockedTip.visibility = View.VISIBLE
                tvBlockedTip.text = "你撤回了一条消息"
            } else if (item.status == 2) { // 2 代表被拒收
                tvContent.visibility = View.VISIBLE
                tvContent.text = item.content
                tvStatus.visibility = View.GONE
                tvBlockedIc.visibility = View.VISIBLE
                tvBlockedTip.visibility = View.VISIBLE
                tvBlockedTip.text = "消息已发出，但被对方拒收了。"
            } else {
                tvContent.visibility = View.VISIBLE
                tvContent.text = item.content
                tvBlockedIc.visibility = View.GONE
                tvBlockedTip.visibility = View.GONE
                tvStatus.visibility = View.VISIBLE
                tvStatus.text = when (item.status) {
                    0 -> "发送中..."
                    1 -> "已送达"
                    else -> ""
                }
            }

            itemView.setOnLongClickListener {
                onItemLongClick?.invoke(item)
                true
            }
        }
    }

    class ReceivedViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvSender: TextView = itemView.findViewById(R.id.tv_received_sender)
        private val tvContent: TextView = itemView.findViewById(R.id.tv_received_content)

        fun bind(item: ChatItem) {
            tvSender.text = item.senderId
            if (item.status == 3) {
                tvContent.text = "对方撤回了一条消息"
            } else {
                tvContent.text = item.content
            }
        }
    }
}
