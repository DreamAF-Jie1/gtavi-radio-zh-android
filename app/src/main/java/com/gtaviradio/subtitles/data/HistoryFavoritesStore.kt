package com.gtaviradio.subtitles.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryRecord(
    val id: Long,
    val wallTimeMs: Long,
    val packId: String,
    val stationTitle: String,
    val trackTitle: String,
    val speaker: String,
    val zhText: String,
    val srcText: String
)

data class FavoriteSong(
    val key: String,
    val savedAtMs: Long,
    val trackTitle: String,
    val stationZh: String,
    val stationEn: String,
    val sampleLine: String
)

data class SessionStats(
    val recognizedLines: Int = 0,
    val recognizedSongs: Int = 0,
    val policeAlerts: Int = 0,
    val sessionStartedAtMs: Long = System.currentTimeMillis()
)

/**
 * 本场识别历史记录（内存 300 条）+ 歌单收藏本（JSON 本地持久化）+ 本局游玩统计。
 */
class HistoryFavoritesStore(context: Context) {
    private val favFile = File(context.filesDir, "favorite_songs.json")
    private val lock = Any()
    private var nextId = 1L

    private val historyList = ArrayDeque<HistoryRecord>(MAX_HISTORY)
    private val seenSongs = LinkedHashSet<String>()
    private var lastLineFingerprint = ""
    private var lastLineAtMs = 0L

    private val _history = MutableStateFlow<List<HistoryRecord>>(emptyList())
    val history: StateFlow<List<HistoryRecord>> = _history.asStateFlow()

    private val _favorites = MutableStateFlow<List<FavoriteSong>>(loadFavoritesFromDisk())
    val favorites: StateFlow<List<FavoriteSong>> = _favorites.asStateFlow()

    private val _stats = MutableStateFlow(SessionStats())
    val stats: StateFlow<SessionStats> = _stats.asStateFlow()

    fun recordLine(
        packId: String,
        stationTitle: String,
        trackTitle: String,
        speaker: String,
        zhText: String,
        srcText: String
    ) {
        val cleanZh = zhText.trim()
        val cleanSrc = srcText.trim()
        if (cleanZh.isEmpty() && cleanSrc.isEmpty()) return

        val now = System.currentTimeMillis()
        val fp = "$packId|$cleanZh|$cleanSrc"
        synchronized(lock) {
            if (fp == lastLineFingerprint && now - lastLineAtMs < 6000L) return
            val top = historyList.firstOrNull()
            if (top != null && top.packId == packId && top.zhText == cleanZh && top.srcText == cleanSrc) return

            lastLineFingerprint = fp
            lastLineAtMs = now
            historyList.addFirst(
                HistoryRecord(
                    id = nextId++,
                    wallTimeMs = now,
                    packId = packId,
                    stationTitle = stationTitle.trim(),
                    trackTitle = trackTitle.trim(),
                    speaker = speaker.trim(),
                    zhText = cleanZh,
                    srcText = cleanSrc
                )
            )
            while (historyList.size > MAX_HISTORY) {
                historyList.removeLast()
            }

            var songsCount = _stats.value.recognizedSongs
            if (packId == "music" && trackTitle.isNotBlank()) {
                val songKey = trackTitle.trim().lowercase(Locale.ROOT)
                if (seenSongs.add(songKey)) {
                    songsCount = seenSongs.size
                }
            }
            val alertsCount = if (packId == "police") _stats.value.policeAlerts + 1 else _stats.value.policeAlerts
            _history.value = historyList.toList()
            _stats.value = _stats.value.copy(
                recognizedLines = _stats.value.recognizedLines + 1,
                recognizedSongs = songsCount,
                policeAlerts = alertsCount
            )
        }
    }

    fun clearHistory() {
        synchronized(lock) {
            historyList.clear()
            lastLineFingerprint = ""
            _history.value = emptyList()
        }
    }

    fun isFavoriteSong(trackTitle: String, stationZh: String): Boolean {
        val k = songKeyOf(trackTitle, stationZh)
        if (k.isEmpty()) return false
        return _favorites.value.any { it.key == k }
    }

    fun toggleFavoriteSong(
        trackTitle: String,
        stationZh: String,
        stationEn: String,
        sampleLine: String
    ): Boolean {
        val cleanTitle = trackTitle.trim().ifEmpty { stationZh.trim().ifEmpty { stationEn.trim() } }
        if (cleanTitle.isEmpty()) return false
        val k = songKeyOf(cleanTitle, stationZh)
        synchronized(lock) {
            val current = _favorites.value.toMutableList()
            val idx = current.indexOfFirst { it.key == k }
            val nowFav: Boolean
            if (idx >= 0) {
                current.removeAt(idx)
                nowFav = false
            } else {
                current.add(
                    0,
                    FavoriteSong(
                        key = k,
                        savedAtMs = System.currentTimeMillis(),
                        trackTitle = cleanTitle,
                        stationZh = stationZh.trim(),
                        stationEn = stationEn.trim(),
                        sampleLine = sampleLine.trim()
                    )
                )
                nowFav = true
            }
            _favorites.value = current
            saveFavoritesToDisk(current)
            return nowFav
        }
    }

    fun removeFavorite(key: String) {
        synchronized(lock) {
            val updated = _favorites.value.filterNot { it.key == key }
            _favorites.value = updated
            saveFavoritesToDisk(updated)
        }
    }

    fun exportFavoritesText(): String {
        val list = _favorites.value
        if (list.isEmpty()) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return buildString {
            appendLine("=== GTA VI 电台收藏歌单 (${list.size} 首) ===")
            list.forEachIndexed { idx, s ->
                val st = listOf(s.stationZh, s.stationEn).filter { it.isNotBlank() }.joinToString(" / ")
                append("${idx + 1}. ${s.trackTitle}")
                if (st.isNotEmpty()) append("  [$st]")
                appendLine("  (${fmt.format(Date(s.savedAtMs))})")
            }
        }
    }

    private fun songKeyOf(trackTitle: String, stationZh: String): String {
        val t = trackTitle.trim().lowercase(Locale.ROOT)
        if (t.isNotEmpty()) return t
        return stationZh.trim().lowercase(Locale.ROOT)
    }

    private fun loadFavoritesFromDisk(): List<FavoriteSong> {
        if (!favFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(favFile.readText(Charsets.UTF_8))
            val out = ArrayList<FavoriteSong>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key")
                val title = o.optString("trackTitle")
                if (key.isBlank() || title.isBlank()) continue
                out.add(
                    FavoriteSong(
                        key = key,
                        savedAtMs = o.optLong("savedAtMs", 0L),
                        trackTitle = title,
                        stationZh = o.optString("stationZh"),
                        stationEn = o.optString("stationEn"),
                        sampleLine = o.optString("sampleLine")
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun saveFavoritesToDisk(list: List<FavoriteSong>) {
        runCatching {
            val arr = JSONArray()
            for (s in list) {
                arr.put(
                    JSONObject()
                        .put("key", s.key)
                        .put("savedAtMs", s.savedAtMs)
                        .put("trackTitle", s.trackTitle)
                        .put("stationZh", s.stationZh)
                        .put("stationEn", s.stationEn)
                        .put("sampleLine", s.sampleLine)
                )
            }
            val tmp = File(favFile.parentFile, favFile.name + ".tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (favFile.exists()) favFile.delete()
            tmp.renameTo(favFile)
        }
    }

    companion object {
        private const val MAX_HISTORY = 300
    }
}
