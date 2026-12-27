package com.oyd.hisensehub

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.*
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
    private lateinit var groupList: ListView
    private lateinit var channelList: ListView
    private var channels: List<Channel> = emptyList()
    private var groups: List<String> = emptyList()
    private var currentGroup = "全部"
    private var shown: List<Channel> = emptyList()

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = ConfigManager(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D10"))
            setPadding(48, 36, 48, 32)
        }
        titleText = TextView(this).apply {
            text = "CTV 直播  加载中…"
            setTextColor(Color.WHITE); textSize = 24f
            setPadding(8, 0, 0, 26)
        }
        root.addView(titleText)

        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        groupList = ListView(this).apply { divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT); dividerHeight = 12; selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT); setPadding(0,0,24,0); clipToPadding = false }
        channelList = ListView(this).apply { divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT); dividerHeight = 12; selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT) }
        body.addView(groupList, LinearLayout.LayoutParams(360, ViewGroup.LayoutParams.MATCH_PARENT))
        body.addView(channelList, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        groupList.setOnItemClickListener { _, _, pos, _ ->
            currentGroup = groups[pos]; showChannels()
        }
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
            if (channels.isEmpty()) {
                titleText.text = "CTV 直播  源加载失败，检查网络或在配置页改源地址"
            } else {
                titleText.text = "CTV 直播  共 ${channels.size} 个频道  ·  长按/菜单键收藏"
            }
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
        groupList.adapter = RowAdapter(groups, big = false)
        showChannels()
    }

    private fun showChannels() {
        val favs = favorites()
        shown = when (currentGroup) {
            "全部" -> channels
            "★ 收藏" -> channels.filter { favs.contains(it.url) }
            else -> channels.filter { it.group == currentGroup }
        }
        channelList.adapter = RowAdapter(shown.map {
            (if (favs.contains(it.url)) "★ " else "") + it.name
        }, big = true)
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

    inner class RowAdapter(private val rows: List<String>, private val big: Boolean) : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(pos: Int) = rows[pos]
        override fun getItemId(pos: Int) = pos.toLong()
        override fun getView(pos: Int, convertView: android.view.View?, parent: ViewGroup?): android.view.View {
            val tv = (convertView as? TextView) ?: TextView(this@LiveActivity)
            tv.text = rows[pos]
            tv.textSize = if (big) 21f else 19f
            tv.setTextColor(Color.parseColor("#C9CDD3"))
            tv.gravity = Gravity.CENTER_VERTICAL
            tv.setPadding(32, 26, 32, 26)
            tv.isFocusable = true
            fun pill(color: String) = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.parseColor(color))
            }
            tv.background = pill("#15181D")
            tv.setOnFocusChangeListener { v, hasFocus ->
                v.background = pill(if (hasFocus) "#2E4A62" else "#15181D")
                (v as TextView).setTextColor(if (hasFocus) Color.WHITE else Color.parseColor("#C9CDD3"))
            }
            return tv
        }
    }
}
