package com.ardyproject.aryoutube

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object PipedClient {

    private val API_BASES = listOf(
        "https://pipedapi.ducks.party",
        "https://api.piped.private.coffee",
        "https://pipedapi.adminforge.de",
        "https://pipedapi.leptons.xyz",
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.owo.si"
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class VideoItem(
        val videoId: String,
        val title: String,
        val uploader: String,
        val thumbnailUrl: String,
        val uploadedDate: String,
        val views: Long,
        val duration: Long,
        val isShort: Boolean
    )

    data class StreamInfo(
        val title: String,
        val uploader: String,
        val thumbnailUrl: String,
        val duration: Long,
        val hls: String?,
        val dash: String?,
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
            Regex("""/watch\?v=([a-zA-Z0-9_-]{11})"""),
            Regex("""/watch/([a-zA-Z0-9_-]{11})""")
        )
        for (p in patterns) {
            p.find(s)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    fun search(query: String, filter: String = "all"): List<VideoItem> {
        val q = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        return fetchItemList("/search?q=$q&filter=$filter")
    }

    fun trending(region: String = "ID"): List<VideoItem> {
        return fetchItemList("/trending?region=$region")
    }

    fun fetchStreams(videoId: String): StreamInfo {
        var lastError: Exception? = null
        for (base in API_BASES) {
            try {
                return parseStreamInfo(getJsonObject(base, "/streams/$videoId"))
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Semua instance Piped gagal")
    }

    private fun fetchItemList(path: String): List<VideoItem> {
        var lastError: Exception? = null
        for (base in API_BASES) {
            try {
                val list = mutableListOf<VideoItem>()
                val body = getRaw(base, path).trim()
                val arr: JSONArray = when {
                    body.startsWith("[") -> JSONArray(body)
                    else -> {
                        val obj = JSONObject(body)
                        obj.optJSONArray("items") ?: JSONArray()
                    }
                }
                for (i in 0 until arr.length()) {
                    parseVideoItem(arr.getJSONObject(i))?.let { list.add(it) }
                }
                if (list.isNotEmpty()) return list
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Piped API kosong / gagal")
    }

    private fun getRaw(base: String, path: String): String {
        val req = Request.Builder()
            .url("$base$path")
            .header("User-Agent", "Aryoutube/2.0 (Android)")
            .header("Accept", "application/json")
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} dari $base")
            return resp.body?.string() ?: throw IllegalStateException("Empty body")
        }
    }

    private fun getJsonObject(base: String, path: String): JSONObject {
        val body = getRaw(base, path).trim()
        return JSONObject(body)
    }

    private fun parseVideoItem(obj: JSONObject): VideoItem? {
        val type = obj.optString("type", "stream")
        if (type == "channel" || type == "playlist") return null
        val url = obj.optString("url", obj.optString("id", ""))
        val id = extractVideoId(url) ?: extractVideoId(obj.optString("id", "")) ?: return null
        return VideoItem(
            videoId = id,
            title = obj.optString("title", "Video"),
            uploader = obj.optString("uploaderName", obj.optString("uploader", "")),
            thumbnailUrl = obj.optString("thumbnail", obj.optString("thumbnailUrl", "")),
            uploadedDate = obj.optString("uploadedDate", ""),
            views = obj.optLong("views", 0),
            duration = obj.optLong("duration", 0),
            isShort = obj.optBoolean("isShort", false)
        )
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
            val muxed = mutableListOf<Triple<Int, String, String>>()
            val onlyVideo = mutableListOf<Triple<Int, String, String>>()
            for (i in 0 until videoStreams.length()) {
                val s = videoStreams.getJSONObject(i)
                val streamUrl = s.optString("url")
                if (streamUrl.isBlank()) continue
                val height = s.optInt("height", 0)
                val quality = s.optString("quality", "${height}p")
                if (s.optBoolean("videoOnly", true)) {
                    onlyVideo.add(Triple(height, streamUrl, quality))
                } else {
                    muxed.add(Triple(height, streamUrl, quality))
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
                val streamUrl = s.optString("url")
                val br = s.optInt("bitrate", 0)
                if (streamUrl.isNotBlank() && br >= bestBitrate) {
                    bestBitrate = br
                    audioOnly = streamUrl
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

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%d:%02d", m, s)
    }

    fun formatViews(v: Long): String {
        if (v <= 0) return ""
        return when {
            v >= 1_000_000_000 -> String.format("%.1fB views", v / 1_000_000_000.0)
            v >= 1_000_000 -> String.format("%.1fM views", v / 1_000_000.0)
            v >= 1_000 -> String.format("%.1fK views", v / 1_000.0)
            else -> "$v views"
        }
    }
}
