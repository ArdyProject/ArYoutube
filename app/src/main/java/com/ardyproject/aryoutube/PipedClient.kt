package com.ardyproject.aryoutube

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Minimal Piped API client — streams without YouTube ads.
 * Docs: https://docs.piped.video/docs/api-documentation/
 */
object PipedClient {

    // Public API instances (fallback order)
    private val API_BASES = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.leptons.xyz",
        "https://pipedapi.adminforge.de",
        "https://pipedapi.nosebs.ru",
        "https://api.piped.private.coffee"
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class StreamInfo(
        val title: String,
        val uploader: String,
        val thumbnailUrl: String,
        val duration: Long,
        val hls: String?,
        val dash: String?,
        /** Best progressive / muxed URL if available */
        val progressiveUrl: String?,
        val videoOnlyUrl: String?,
        val audioOnlyUrl: String?,
        val qualityLabel: String
    )

    fun extractVideoId(urlOrId: String): String? {
        val s = urlOrId.trim()
        if (s.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) return s
        val patterns = listOf(
            Regex("""[?&]v=([a-zA-Z0-9_-]{11})"""),
            Regex("""youtu\.be/([a-zA-Z0-9_-]{11})"""),
            Regex("""/shorts/([a-zA-Z0-9_-]{11})"""),
            Regex("""/embed/([a-zA-Z0-9_-]{11})"""),
            Regex("""/watch/([a-zA-Z0-9_-]{11})"""),
            Regex("""piped\.[^/]+/watch\?v=([a-zA-Z0-9_-]{11})"""),
            Regex("""/watch\?v=([a-zA-Z0-9_-]{11})""")
        )
        for (p in patterns) {
            p.find(s)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    fun fetchStreams(videoId: String): StreamInfo {
        var lastError: Exception? = null
        for (base in API_BASES) {
            try {
                return fetchStreamsFrom(base, videoId)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("All Piped instances failed")
    }

    private fun fetchStreamsFrom(base: String, videoId: String): StreamInfo {
        val req = Request.Builder()
            .url("$base/streams/$videoId")
            .header("User-Agent", "Aryoutube/2.0 (Android)")
            .header("Accept", "application/json")
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Piped HTTP ${resp.code} from $base")
            }
            val body = resp.body?.string() ?: throw IllegalStateException("Empty body")
            val json = JSONObject(body)
            return parseStreamInfo(json)
        }
    }

    private fun parseStreamInfo(json: JSONObject): StreamInfo {
        val title = json.optString("title", "Video")
        val uploader = json.optString("uploader", "")
        val thumb = json.optString("thumbnailUrl", "")
        val duration = json.optLong("duration", 0)
        val hls = json.optString("hls").takeIf { it.isNotBlank() && it != "null" }
        val dash = json.optString("dash").takeIf { it.isNotBlank() && it != "null" }

        var progressive: String? = null
        var progressiveQuality = ""
        var videoOnly: String? = null
        var videoOnlyQuality = ""
        var audioOnly: String? = null

        val videoStreams = json.optJSONArray("videoStreams")
        if (videoStreams != null) {
            // Prefer muxed (videoOnly == false), highest quality
            val muxed = mutableListOf<Triple<Int, String, String>>() // height, url, quality
            val onlyVideo = mutableListOf<Triple<Int, String, String>>()
            for (i in 0 until videoStreams.length()) {
                val s = videoStreams.getJSONObject(i)
                val url = s.optString("url")
                if (url.isBlank()) continue
                val height = s.optInt("height", 0)
                val quality = s.optString("quality", "${height}p")
                val isVideoOnly = s.optBoolean("videoOnly", true)
                if (isVideoOnly) {
                    onlyVideo.add(Triple(height, url, quality))
                } else {
                    muxed.add(Triple(height, url, quality))
                }
            }
            muxed.maxByOrNull { it.first }?.let {
                progressive = it.second
                progressiveQuality = it.third
            }
            onlyVideo.maxByOrNull { it.first }?.let {
                videoOnly = it.second
                videoOnlyQuality = it.third
            }
        }

        val audioStreams = json.optJSONArray("audioStreams")
        if (audioStreams != null) {
            var bestBitrate = -1
            for (i in 0 until audioStreams.length()) {
                val s = audioStreams.getJSONObject(i)
                val url = s.optString("url")
                val br = s.optInt("bitrate", 0)
                if (url.isNotBlank() && br >= bestBitrate) {
                    bestBitrate = br
                    audioOnly = url
                }
            }
        }

        val label = when {
            progressiveQuality.isNotBlank() -> progressiveQuality
            videoOnlyQuality.isNotBlank() -> videoOnlyQuality
            hls != null -> "HLS"
            dash != null -> "DASH"
            else -> "auto"
        }

        return StreamInfo(
            title = title,
            uploader = uploader,
            thumbnailUrl = thumb,
            duration = duration,
            hls = hls,
            dash = dash,
            progressiveUrl = progressive,
            videoOnlyUrl = videoOnly,
            audioOnlyUrl = audioOnly,
            qualityLabel = label
        )
    }
}
