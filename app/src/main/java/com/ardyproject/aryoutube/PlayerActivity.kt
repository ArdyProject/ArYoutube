package com.ardyproject.aryoutube

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.View
import android.view.WindowManager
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.dash.DashMediaSource
import com.ardyproject.aryoutube.databinding.ActivityPlayerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPlayerBinding
    private var player: ExoPlayer? = null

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
            Toast.makeText(this, "Video ID tidak valid", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        loadAndPlay(videoId)
    }

    private fun loadAndPlay(videoId: String) {
        binding.loadingBox.visibility = View.VISIBLE
        binding.tvPlayerStatus.text = "Mengambil stream dari Piped…"

        lifecycleScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    PipedClient.fetchStreams(videoId)
                }
                binding.tvPlayerTitle.text = info.title
                binding.tvPlayerStatus.text = "Kualitas: ${info.qualityLabel}"
                startPlayer(info)
            } catch (e: Exception) {
                binding.tvPlayerStatus.text = "Gagal: ${e.message}"
                Toast.makeText(
                    this@PlayerActivity,
                    "Gagal memuat stream: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun startPlayer(info: PipedClient.StreamInfo) {
        releasePlayer()
        val exo = ExoPlayer.Builder(this).build()
        player = exo
        binding.playerView.player = exo

        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Aryoutube/2.0 (ExoPlayer)")
            .setAllowCrossProtocolRedirects(true)

        val mediaSource = when {
            // Progressive muxed (video+audio satu file) — paling simpel
            !info.progressiveUrl.isNullOrBlank() -> {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(info.progressiveUrl))
            }
            // HLS (live / adaptive)
            !info.hls.isNullOrBlank() -> {
                HlsMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(
                        MediaItem.Builder()
                            .setUri(info.hls)
                            .setMimeType(MimeTypes.APPLICATION_M3U8)
                            .build()
                    )
            }
            // DASH
            !info.dash.isNullOrBlank() -> {
                DashMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(
                        MediaItem.Builder()
                            .setUri(info.dash)
                            .setMimeType(MimeTypes.APPLICATION_MPD)
                            .build()
                    )
            }
            // Video-only + audio-only merge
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
                binding.tvPlayerStatus.text = "Tidak ada stream tersedia"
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
                if (state == Player.STATE_ENDED) {
                    // stay on end frame
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                binding.loadingBox.visibility = View.VISIBLE
                binding.tvPlayerStatus.text = "Error: ${error.message}"
            }
        })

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
        super.onDestroy()
    }
}
