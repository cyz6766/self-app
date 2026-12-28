package com.oyd.hisensehub

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.*
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import okhttp3.Request

data class Channel(val name: String, val url: String, val group: String)

object LiveParser {
    fun parse(text: String): List<Channel> {
        val out = mutableListOf<Channel>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.any { it.startsWith("#EXTM3U") || it.startsWith("#EXTINF") }) {
            var name = ""; var group = "全部"
            for (line in lines) {
                when {
                    line.startsWith("#EXTINF") -> {
                        name = line.substringAfterLast(",").trim()
                        val m = Regex("""group-title="([^"]*)"""").find(line)
                        group = m?.groupValues?.get(1)?.ifEmpty { "全部" } ?: "全部"
                    }
                    line.startsWith("#") -> {}
                    line.startsWith("http") -> {
                        if (name.isNotEmpty()) out.add(Channel(name, line, group))
                        name = ""
                    }
                }
            }
        } else {
            var group = "全部"
            for (line in lines) {
                if (line.contains("#genre#")) {
                    group = line.substringBefore(",").trim().ifEmpty { "全部" }
                } else if (line.contains(",")) {
                    val name = line.substringBefore(",").trim()
                    val url = line.substringAfter(",").trim()
                    if (name.isNotEmpty() && url.startsWith("http")) out.add(Channel(name, url, group))
                }
            }
        }
        return out
    }
}


class LiveActivity : AppCompatActivity() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var cfg: ConfigManager
    private lateinit var titleText: TextView
    private lateinit var tabRow: LinearLayout
    private lateinit var channelList: ListView
    private var channels: List<Channel> = emptyList()
    private var groups: List<String> = emptyList()
    private var currentGroup = "全部"
    private var shown: List<Channel> = emptyList()
    private val tabViews = mutableListOf<TextView>()

    private val favPrefs by lazy { getSharedPreferences("live_fav", Context.MODE_PRIVATE) }
    private fun favorites(): MutableSet<String> =
        (favPrefs.getStringSet("urls", emptySet()) ?: emptySet()).toMutableSet()
    private fun toggleFavorite(ch: Channel) {
        val favs = favorites()
        if (favs.contains(ch.url)) favs.remove(ch.url) else favs.add(ch.url)
        favPrefs.edit().putStringSet("urls", favs).apply()
        Toast.makeText(this, if (favs.contains(ch.url)) "已收藏 ${ch.name}" else "已取消收藏 ${ch.name}", Toast.LENGTH_SHORT).show()
        refreshGroups()
    }

    private fun pill(color: String, radius: Float = 16f) = GradientDrawable().apply {
        cornerRadius = radius; setColor(Color.parseColor(color))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = ConfigManager(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#14161C"), Color.parseColor("#07080B")))
            setPadding(56, 40, 56, 36)
        }
        // 顶栏：红色标 + 标题 + 频道数
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "▶"; setTextColor(Color.WHITE); textSize = 20f; gravity = Gravity.CENTER
            background = pill("#E50914", 14f); setPadding(22, 10, 22, 10)
        })
        titleText = TextView(this).apply {
            text = "  CTV 直播"; setTextColor(Color.WHITE); textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
        }
        header.addView(titleText)
        header.addView(TextView(this).apply {
            text = "   长按 / 菜单键收藏 · 播放时数字键选台"
            setTextColor(Color.parseColor("#8A8F98")); textSize = 15f
        })
        root.addView(header)

        // 分组横向页签
        tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 30, 0, 22) }
        val tabScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(tabRow)
        }
        root.addView(tabScroll)

        channelList = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            dividerHeight = 10
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            clipToPadding = false
        }
        root.addView(channelList, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        channelList.setOnItemClickListener { _, _, pos, _ -> play(pos) }
        channelList.setOnItemLongClickListener { _, _, pos, _ -> toggleFavorite(shown[pos]); true }
        load()
    }

    private fun load() {
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    val req = Request.Builder().url(cfg.liveUrl)
                        .header("User-Agent", "Mozilla/5.0").build()
                    NetworkHelper.getClient().newCall(req).execute().body?.string() ?: ""
                } catch (e: Exception) { "" }
            }
            channels = LiveParser.parse(text)
            titleText.text = if (channels.isEmpty()) "  CTV 直播 · 源加载失败"
                else "  CTV 直播 · ${channels.size} 个频道"
            refreshGroups()
        }
    }

    private fun refreshGroups() {
        val favs = favorites()
        val gs = mutableListOf("全部")
        if (channels.any { favs.contains(it.url) }) gs.add("★ 收藏")
        gs.addAll(channels.map { it.group }.distinct())
        groups = gs
        if (!groups.contains(currentGroup)) currentGroup = "全部"
        tabRow.removeAllViews(); tabViews.clear()
        for (g in groups) {
            val tab = TextView(this).apply {
                text = g; textSize = 19f; isFocusable = true; isClickable = true
                setPadding(36, 16, 36, 16)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = 16 }
            }
            fun style(focused: Boolean) {
                val active = g == currentGroup
                tab.background = pill(when { focused -> "#E50914"; active -> "#3A3F4A"; else -> "#1B1E25" }, 28f)
                tab.setTextColor(if (focused || active) Color.WHITE else Color.parseColor("#A7ACB5"))
                tab.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            style(false)
            tab.setOnFocusChangeListener { _, f -> style(f) }
            tab.setOnClickListener { currentGroup = g; refreshGroups(); channelList.requestFocus() }
            tabRow.addView(tab); tabViews.add(tab)
        }
        showChannels()
    }

    private fun showChannels() {
        val favs = favorites()
        shown = when (currentGroup) {
            "全部" -> channels
            "★ 收藏" -> channels.filter { favs.contains(it.url) }
            else -> channels.filter { it.group == currentGroup }
        }
        channelList.adapter = ChannelAdapter(favs)
    }

    private fun play(pos: Int) {
        val intent = Intent(this, PlayerActivity::class.java).apply {
            putExtra("url", shown[pos].url)
            putExtra("title", shown[pos].name)
            putStringArrayListExtra("ch_names", ArrayList(shown.map { it.name }))
            putStringArrayListExtra("ch_urls", ArrayList(shown.map { it.url }))
            putExtra("ch_index", pos)
        }
        startActivity(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU && channelList.hasFocus()) {
            val pos = channelList.selectedItemPosition
            if (pos in shown.indices) { toggleFavorite(shown[pos]); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() { super.onDestroy(); scope.cancel() }

    inner class ChannelAdapter(private val favs: Set<String>) : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(pos: Int) = shown[pos]
        override fun getItemId(pos: Int) = pos.toLong()
        override fun getView(pos: Int, convertView: android.view.View?, parent: ViewGroup?): android.view.View {
            val ch = shown[pos]
            val row = LinearLayout(this@LiveActivity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                isFocusable = true; isClickable = true
                setPadding(30, 22, 30, 22)
                background = pill("#15181F", 18f)
            }
            val num = TextView(this@LiveActivity).apply {
                text = "${pos + 1}"; textSize = 19f; gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#FF6B72")); typeface = Typeface.DEFAULT_BOLD
                background = pill("#26202A", 12f); setPadding(0, 8, 0, 8)
                layoutParams = LinearLayout.LayoutParams(96, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val name = TextView(this@LiveActivity).apply {
                text = ch.name; textSize = 22f
                setTextColor(Color.parseColor("#E8EAED")); setPadding(30, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val meta = TextView(this@LiveActivity).apply {
                text = (if (favs.contains(ch.url)) "★  " else "") + ch.group
                textSize = 16f; setTextColor(Color.parseColor("#7C828C"))
            }
            row.addView(num); row.addView(name); row.addView(meta)
            row.setOnFocusChangeListener { v, f ->
                v.background = pill(if (f) "#E50914" else "#15181F", 18f)
                name.setTextColor(Color.WHITE)
                meta.setTextColor(if (f) Color.parseColor("#FFD7D9") else Color.parseColor("#7C828C"))
                num.setTextColor(if (f) Color.WHITE else Color.parseColor("#FF6B72"))
                num.background = pill(if (f) "#B00610" else "#26202A", 12f)
                if (!f) name.setTextColor(Color.parseColor("#E8EAED"))
            }
            return row
        }
    }
}
