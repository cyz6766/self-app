package com.oyd.hisensehub

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.LinearLayout
import android.os.Handler
import android.os.Looper
import android.view.View
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.view.Gravity
import androidx.appcompat.app.AppCompatActivity
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.DefaultLoadControl
import com.google.android.exoplayer2.ext.okhttp.OkHttpDataSource
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.ui.StyledPlayerView

class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private var chNames: List<String> = emptyList()
    private var chUrls: List<String> = emptyList()
    private var chIndex: Int = -1
    private lateinit var titleOverlay: TextView
    private lateinit var infoBar: LinearLayout
    private lateinit var infoText: TextView
    private lateinit var clockText: TextView
    private lateinit var digitOverlay: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var digitBuffer = ""
    private val hideInfo = Runnable { infoBar.visibility = View.GONE }
    private val commitDigits = Runnable {
        val n = digitBuffer.toIntOrNull(); digitBuffer = ""
        digitOverlay.visibility = View.GONE
        if (n != null && chUrls.isNotEmpty() && n in 1..chUrls.size) switchChannel(n - 1)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val videoUrl = intent.getStringExtra("url") ?: return finish()

        // 绑定带 TLS 1.2 补丁与 302 重定向追踪的 OkHttp 引擎（防止阿里云盘/百度网盘防盗链报403）
        val dataSourceFactory = OkHttpDataSource.Factory(NetworkHelper.getClient())
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")

        // 直播快速起播：小缓冲、切台后尽快出画
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(5_000, 30_000, 800, 1_500)
            .build()
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()

        val playerView = StyledPlayerView(this).apply {
            setBackgroundColor(Color.BLACK)
            player = this@PlayerActivity.player
            setKeepContentOnPlayerReset(true) // 切台保留上一帧，不黑屏闪烁
            useController = false
        }

        titleOverlay = TextView(this).apply { visibility = View.GONE }
        chNames = intent.getStringArrayListExtra("ch_names") ?: emptyList()
        chUrls = intent.getStringArrayListExtra("ch_urls") ?: emptyList()
        chIndex = intent.getIntExtra("ch_index", -1)

        // 底部信息条：频道号+名称 | 时钟，换台时显示几秒
        infoText = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 26f; typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        clockText = TextView(this).apply {
            setTextColor(Color.parseColor("#C9CDD3")); textSize = 22f
        }
        infoBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = 20f; setColor(Color.parseColor("#CC101218"))
            }
            setPadding(40, 26, 40, 26)
            addView(TextView(this@PlayerActivity).apply {
                text = "▶"; setTextColor(Color.WHITE); textSize = 18f; gravity = Gravity.CENTER
                background = GradientDrawable().apply { cornerRadius = 12f; setColor(Color.parseColor("#E50914")) }
                setPadding(20, 8, 20, 8)
            })
            addView(infoText.apply { setPadding(28, 0, 0, 0) })
            addView(clockText)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM).apply { setMargins(48, 0, 48, 44) }
        }
        digitOverlay = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 72f; typeface = Typeface.DEFAULT_BOLD
            setBackgroundColor(Color.parseColor("#99000000")); setPadding(48, 20, 48, 20)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END).apply { setMargins(0, 48, 56, 0) }
        }
        setContentView(FrameLayout(this).apply {
            addView(playerView); addView(infoBar); addView(digitOverlay)
        })
        showInfo()

        if (chUrls.isNotEmpty() && chIndex in chUrls.indices) {
            // 全频道进播放列表，播放器自动预加载下一台，切台近乎无缝
            player?.setMediaItems(chUrls.map { MediaItem.fromUri(it) }, chIndex, 0L)
        } else {
            player?.setMediaItem(MediaItem.fromUri(videoUrl))
        }
        player?.prepare()
        player?.playWhenReady = true
    }

    // 适配海信遥控器：左右键快退/快进15秒，确定键暂停/播放
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val p = player ?: return super.onKeyDown(keyCode, event)
        if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 && chUrls.isNotEmpty()) {
            if (digitBuffer.length < 3) digitBuffer += (keyCode - KeyEvent.KEYCODE_0).toString()
            digitOverlay.text = digitBuffer; digitOverlay.visibility = View.VISIBLE
            handler.removeCallbacks(commitDigits)
            handler.postDelayed(commitDigits, 1500)
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                p.seekTo(p.currentPosition + 15_000)
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                p.seekTo((p.currentPosition - 15_000).coerceAtLeast(0))
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                if (chUrls.isNotEmpty()) switchChannel((chIndex - 1 + chUrls.size) % chUrls.size); return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (chUrls.isNotEmpty()) switchChannel((chIndex + 1) % chUrls.size); return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (p.isPlaying) p.pause() else p.play()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showInfo() {
        val name = chNames.getOrElse(chIndex) { intent.getStringExtra("title") ?: "" }
        infoText.text = if (chIndex >= 0) "${chIndex + 1}  $name" else name
        clockText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        infoBar.visibility = View.VISIBLE
        handler.removeCallbacks(hideInfo)
        handler.postDelayed(hideInfo, 4000)
    }

    private fun switchChannel(idx: Int) {
        chIndex = idx
        showInfo()
        if (player?.mediaItemCount == chUrls.size) {
            player?.seekTo(idx, 0L)
        } else {
            player?.setMediaItem(MediaItem.fromUri(chUrls[idx]))
            player?.prepare()
        }
        player?.playWhenReady = true
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        player?.release()
    }
}
