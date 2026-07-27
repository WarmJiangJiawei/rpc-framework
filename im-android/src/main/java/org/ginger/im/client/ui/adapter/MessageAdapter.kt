package org.ginger.im.client.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.viewmodel.ChatViewModel.ChatItem

/**
 * Kotlin 版本的实时聊天气泡 RecyclerView 适配器
 *
 * @author ginger
 */
class MessageAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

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
            SentViewHolder(view)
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

    class SentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvContent: TextView = itemView.findViewById(R.id.tv_sent_content)
        private val tvStatus: TextView = itemView.findViewById(R.id.tv_sent_status)

        fun bind(item: ChatItem) {
            tvContent.text = item.content
            tvStatus.text = when (item.status) {
                0 -> "发送中..."
                1 -> "已送达"
                else -> "已拦截"
            }
        }
    }

    class ReceivedViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvSender: TextView = itemView.findViewById(R.id.tv_received_sender)
        private val tvContent: TextView = itemView.findViewById(R.id.tv_received_content)

        fun bind(item: ChatItem) {
            tvSender.text = item.senderId
            tvContent.text = item.content
        }
    }
}
