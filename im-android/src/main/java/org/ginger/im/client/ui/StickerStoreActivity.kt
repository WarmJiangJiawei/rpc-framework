package org.ginger.im.client.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.ginger.im.client.R
import org.ginger.im.client.config.AppConfig
import org.ginger.im.client.network.ApiClient
import org.ginger.im.client.network.ImTcpClient
import org.ginger.im.client.util.ThemeManager

/**
 * 微信 1:1 在线表情包商城与授权管理 Activity
 *
 * @author ginger
 */
class StickerStoreActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var rvStickerPacks: RecyclerView

    private var currentUserId: String = ""
    private val packList = mutableListOf<StickerPackModel>()
    private var adapter: StickerStoreAdapter? = null

    data class StickerPackModel(
        val packId: String,
        val packName: String,
        val packType: Int, // 0-通用包, 1-VIP专属包
        val description: String,
        val previewIcon: String,
        var isInstalled: Boolean = true
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.initTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sticker_store)

        currentUserId = intent.getStringExtra("currentUserId") ?: ImTcpClient.userId

        btnBack = findViewById(R.id.btn_sticker_store_back)
        rvStickerPacks = findViewById(R.id.rv_sticker_store_list)

        btnBack.setOnClickListener { finish() }

        rvStickerPacks.layoutManager = GridLayoutManager(this, 1)
        adapter = StickerStoreAdapter(packList) { pack ->
            pack.isInstalled = !pack.isInstalled
            adapter?.notifyDataSetChanged()
            Toast.makeText(this, if (pack.isInstalled) "已添加【${pack.packName}】到聊天表情面板！" else "已卸载【${pack.packName}】", Toast.LENGTH_SHORT).show()
        }
        rvStickerPacks.adapter = adapter

        fetchStickerPacks()
    }

    private fun fetchStickerPacks() {
        // 初始填充表情包分类
        packList.clear()
        packList.add(StickerPackModel("sp1", "阿柴汪汪通用表情包", 0, "超萌狗头吃瓜、点赞、流汗经典 6 组萌宠动态表情包", "🐶", isInstalled = true))
        packList.add(StickerPackModel("sp2", "VIP 尊贵黑金专属包", 1, "皇冠、钻石致富、专属黑卡尊享奢华 6 组特权包", "👑", isInstalled = true))
        packList.add(StickerPackModel("sp3", "职场打工人表情包", 0, "打卡、摸鱼、收到、搬砖高频工作沟通表情", "💼", isInstalled = false))
        packList.add(StickerPackModel("sp4", "二次元动感表情包", 1, "燃爆动感、暴走恶搞、萌系萝莉热血套图", "⚡", isInstalled = false))

        ApiClient.fetchMyStickers(AppConfig.baseUrl, currentUserId, object : ApiClient.ApiCallback<Map<String, Any>> {
            override fun onSuccess(result: Map<String, Any>) {
                runOnUiThread {
                    adapter?.notifyDataSetChanged()
                }
            }
            override fun onError(errorMsg: String) {}
        })
    }

    class StickerStoreAdapter(
        private val list: List<StickerPackModel>,
        private val onActionClick: (StickerPackModel) -> Unit
    ) : RecyclerView.Adapter<StickerStoreAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvIcon: TextView = v.findViewById(R.id.tv_pack_icon)
            val tvName: TextView = v.findViewById(R.id.tv_pack_name)
            val tvDesc: TextView = v.findViewById(R.id.tv_pack_desc)
            val btnAction: Button = v.findViewById(R.id.btn_pack_action)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_sticker_pack_cell, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            holder.tvIcon.text = item.previewIcon
            holder.tvName.text = item.packName + if (item.packType == 1) " [VIP]" else ""
            holder.tvDesc.text = item.description

            if (item.isInstalled) {
                holder.btnAction.text = "移除"
                holder.btnAction.setBackgroundColor(android.graphics.Color.parseColor("#E53935"))
            } else {
                holder.btnAction.text = "添加"
                holder.btnAction.setBackgroundColor(android.graphics.Color.parseColor("#1AAD19"))
            }

            holder.btnAction.setOnClickListener { onActionClick(item) }
        }

        override fun getItemCount(): Int = list.size
    }
}
