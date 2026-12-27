package com.oyd.hisensehub

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import kotlinx.coroutines.*

class MainActivity : AppCompatActivity() {
    private lateinit var cfg: ConfigManager
    private lateinit var webServer: WebConfigServer
    private lateinit var recyclerView: RecyclerView
    private lateinit var statusText: TextView
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = ConfigManager(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101216"))
            setPadding(48, 32, 48, 24)
        }

        val ip = MediaRepository.getLocalIpAddress(this)
        statusText = TextView(this).apply {
            text = "📺 HisenseHub  |  手机浏览器打开 http://$ip:8088 配置片源"
            setTextColor(Color.parseColor("#00A8FF"))
            textSize = 18f
            setPadding(0, 0, 0, 24)
        }
        val topBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val liveBtn = Button(this).apply {
            text = "📺 直播"
            textSize = 20f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1F6FEB"))
            isFocusable = true
            setOnClickListener { startActivity(Intent(this@MainActivity, LiveActivity::class.java)) }
            setOnFocusChangeListener { v, f -> v.setBackgroundColor(Color.parseColor(if (f) "#00A8FF" else "#1F6FEB")) }
        }
        topBar.addView(liveBtn, LinearLayout.LayoutParams(260, 90))
        statusText.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        topBar.addView(statusText)
        root.addView(topBar)

        recyclerView = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, 5) // 一排5张海报
        }
        root.addView(recyclerView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)

        // 启动手机配置网页服务
        webServer = WebConfigServer(8088, cfg) {
            runOnUiThread { loadMedia() }
        }
        try { webServer.start() } catch (e: Exception) { e.printStackTrace() }

        loadMedia()
    }

    private fun loadMedia() {
        statusText.text = "⏳ 正在加载 Emby 与 Alist 片源..."
        scope.launch {
            val items = withContext(Dispatchers.IO) { MediaRepository.fetchAllMedia(cfg) }
            val ip = MediaRepository.getLocalIpAddress(this@MainActivity)
            if (items.isEmpty()) {
                statusText.text = "⚠️ 暂无片源，请用手机访问 http://$ip:8088 填写 Alist / Emby 地址"
            } else {
                statusText.text = "📺 HisenseHub (共 ${items.size} 部)  |  配置地址: http://$ip:8088"
            }
            recyclerView.adapter = PosterAdapter(items) { item ->
                val intent = Intent(this@MainActivity, PlayerActivity::class.java).apply {
                    putExtra("url", item.streamUrl)
                    putExtra("title", item.title)
                }
                startActivity(intent)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        webServer.stop()
        scope.cancel()
    }

    class PosterAdapter(
        private val items: List<MediaItem>,
        private val onClick: (MediaItem) -> Unit
    ) : RecyclerView.Adapter<PosterAdapter.VH>() {

        class VH(val box: LinearLayout, val img: ImageView, val title: TextView) : RecyclerView.ViewHolder(box)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val box = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(12, 12, 12, 12)
                isFocusable = true
                isFocusableInTouchMode = true
                setBackgroundColor(Color.parseColor("#1A1D24"))
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 360
                ).apply { setMargins(12, 12, 12, 12) }
            }
            val img = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.parseColor("#2A2E38"))
            }
            val title = TextView(parent.context).apply {
                setTextColor(Color.WHITE)
                textSize = 14f
                maxLines = 1
                gravity = Gravity.CENTER
                setPadding(0, 8, 0, 0)
            }
            box.addView(img, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 270))
            box.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return VH(box, img, title)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.title.text = "[${item.source}] ${item.title}"
            if (item.posterUrl.isNotEmpty()) {
                Glide.with(holder.img.context).load(item.posterUrl).into(holder.img)
            }
            // 电视遥控器焦点放大高亮效果
            holder.box.setOnFocusChangeListener { v, hasFocus ->
                v.scaleX = if (hasFocus) 1.08f else 1.0f
                v.scaleY = if (hasFocus) 1.08f else 1.0f
                v.setBackgroundColor(if (hasFocus) Color.parseColor("#00A8FF") else Color.parseColor("#1A1D24"))
            }
            holder.box.setOnClickListener { onClick(item) }
        }

        override fun getItemCount() = items.size
    }
}
