package com.oyd.hisensehub

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.view.Gravity
import androidx.appcompat.app.AppCompatActivity
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.ext.okhttp.OkHttpDataSource
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.ui.StyledPlayerView

class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private var chNames: List<String> = emptyList()
    private var chUrls: List<String> = emptyList()
    private var chIndex: Int = -1
    private lateinit var titleOverlay: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val videoUrl = intent.getStringExtra("url") ?: return finish()

        // 绑定带 TLS 1.2 补丁与 302 重定向追踪的 OkHttp 引擎（防止阿里云盘/百度网盘防盗链报403）
        val dataSourceFactory = OkHttpDataSource.Factory(NetworkHelper.getClient())
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()

        val playerView = StyledPlayerView(this).apply {
            setBackgroundColor(Color.BLACK)
            player = this@PlayerActivity.player
        }

        titleOverlay = TextView(this).apply {
            text = intent.getStringExtra("title") ?: ""
            setTextColor(Color.WHITE); textSize = 24f
            setBackgroundColor(Color.parseColor("#66000000"))
            setPadding(32, 16, 32, 16)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START)
        }
        chNames = intent.getStringArrayListExtra("ch_names") ?: emptyList()
        chUrls = intent.getStringArrayListExtra("ch_urls") ?: emptyList()
        chIndex = intent.getIntExtra("ch_index", -1)
        setContentView(FrameLayout(this).apply { addView(playerView); addView(titleOverlay) })

        player?.setMediaItem(MediaItem.fromUri(videoUrl))
        player?.prepare()
        player?.playWhenReady = true
    }

    // 适配海信遥控器：左右键快退/快进15秒，确定键暂停/播放
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val p = player ?: return super.onKeyDown(keyCode, event)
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

    private fun switchChannel(idx: Int) {
        chIndex = idx
        titleOverlay.text = chNames.getOrElse(idx) { "" }
        player?.setMediaItem(MediaItem.fromUri(chUrls[idx]))
        player?.prepare()
        player?.playWhenReady = true
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
    }
}
