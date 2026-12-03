package com.ardyproject.aryoutube

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.ardyproject.aryoutube.databinding.ActivityPlayerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPlayerBinding
    private var player: ExoPlayer? = null
    private var fallbackWeb: WebView? = null
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    companion object {
        const val EXTRA_VIDEO_ID = "video_id"
        const val EXTRA_TITLE = "title"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        binding.btnClosePlayer.setOnClickListener { finish() }

        val videoId = intent.getStringExtra(EXTRA_VIDEO_ID)
        val titleHint = intent.getStringExtra(EXTRA_TITLE)
        if (titleHint != null) binding.tvPlayerTitle.text = titleHint

        if (videoId.isNullOrBlank()) {
            Toast.makeText(this, "ID video tidak valid", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        loadAndPlay(videoId)
    }

    private fun loadAndPlay(videoId: String) {
        binding.loadingBox.visibility = View.VISIBLE
        binding.tvPlayerStatus.text = "Mengambil stream (Piped)…"

        lifecycleScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    PipedClient.fetchStreams(videoId)
                }
                binding.tvPlayerTitle.text = info.title
                val hasStream = !info.progressiveUrl.isNullOrBlank() ||
                    !info.hls.isNullOrBlank() ||
                    !info.dash.isNullOrBlank() ||
                    (!info.videoOnlyUrl.isNullOrBlank() && !info.audioOnlyUrl.isNullOrBlank()) ||
                    !info.videoOnlyUrl.isNullOrBlank()

                if (!hasStream) {
                    binding.tvPlayerStatus.text = "Stream Piped kosong — mode cadangan…"
                    startFallbackWebPlayer(videoId)
                    return@launch
                }

                binding.tvPlayerStatus.text = "Kualitas: ${info.qualityLabel}"
                startExoPlayer(info)
            } catch (e: Exception) {
                binding.tvPlayerStatus.text = "Piped gagal, mode cadangan…"
                startFallbackWebPlayer(videoId)
            }
        }
    }

    private fun startExoPlayer(info: PipedClient.StreamInfo) {
        releasePlayer()
        val exo = ExoPlayer.Builder(this).build()
        player = exo
        binding.playerView.visibility = View.VISIBLE
        binding.playerView.player = exo

        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Aryoutube/2.1 (ExoPlayer)")
            .setAllowCrossProtocolRedirects(true)

        val mediaSource = when {
            !info.progressiveUrl.isNullOrBlank() -> {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(info.progressiveUrl))
            }
            !info.hls.isNullOrBlank() -> {
                HlsMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(
                        MediaItem.Builder()
                            .setUri(info.hls)
                            .setMimeType(MimeTypes.APPLICATION_M3U8)
                            .build()
                    )
            }
            !info.dash.isNullOrBlank() -> {
                DashMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(
                        MediaItem.Builder()
                            .setUri(info.dash)
                            .setMimeType(MimeTypes.APPLICATION_MPD)
                            .build()
                    )
            }
            !info.videoOnlyUrl.isNullOrBlank() && !info.audioOnlyUrl.isNullOrBlank() -> {
                val videoSrc = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(info.videoOnlyUrl))
                val audioSrc = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(info.audioOnlyUrl))
                MergingMediaSource(videoSrc, audioSrc)
            }
            !info.videoOnlyUrl.isNullOrBlank() -> {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(info.videoOnlyUrl))
            }
            !info.audioOnlyUrl.isNullOrBlank() -> {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(info.audioOnlyUrl))
            }
            else -> {
                startFallbackWebPlayer(intent.getStringExtra(EXTRA_VIDEO_ID) ?: return)
                return
            }
        }

        exo.setMediaSource(mediaSource)
        exo.prepare()
        exo.playWhenReady = true
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY || state == Player.STATE_BUFFERING) {
                    binding.loadingBox.visibility = View.GONE
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                binding.tvPlayerStatus.text = "ExoPlayer error — mode cadangan…"
                val id = intent.getStringExtra(EXTRA_VIDEO_ID) ?: return
                startFallbackWebPlayer(id)
            }
        })

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    /** Cadangan: embed YouTube (bisa ada iklan) supaya tetap bisa nonton jika Piped down. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun startFallbackWebPlayer(videoId: String) {
        releasePlayer()
        binding.playerView.visibility = View.GONE
        binding.loadingBox.visibility = View.GONE

        if (fallbackWeb != null) return

        val web = WebView(this)
        fallbackWeb = web
        web.setBackgroundColor(Color.BLACK)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString =
                "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                (binding.playerRoot as ViewGroup).addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }

            override fun onHideCustomView() {
                customView?.let { (binding.playerRoot as ViewGroup).removeView(it) }
                customViewCallback?.onCustomViewHidden()
                customView = null
                customViewCallback = null
            }
        }

        (binding.playerRoot as ViewGroup).addView(
            web,
            0,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // Embed — lebih ringan; autoplay
        val html = """
            <!DOCTYPE html><html><head>
            <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
            <style>html,body{margin:0;background:#000;height:100%;}iframe{position:fixed;inset:0;width:100%;height:100%;border:0;}</style>
            </head><body>
            <iframe src="https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&playsinline=1&rel=0&modestbranding=1"
              allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
              allowfullscreen></iframe>
            </body></html>
        """.trimIndent()
        web.loadDataWithBaseURL("https://www.youtube-nocookie.com/", html, "text/html", "utf-8", null)

        Toast.makeText(
            this,
            "Mode cadangan: embed YouTube (instance Piped sedang bermasalah)",
            Toast.LENGTH_LONG
        ).show()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun releasePlayer() {
        player?.release()
        player = null
        binding.playerView.player = null
    }

    override fun onStop() {
        super.onStop()
        player?.playWhenReady = false
    }

    override fun onDestroy() {
        releasePlayer()
        fallbackWeb?.destroy()
        fallbackWeb = null
        super.onDestroy()
    }
}
