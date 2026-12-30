package com.gtaviradio.subtitles.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class OfflineSearchHit(
    val packId: String,
    val packLabel: String,
    val station: String,
    val trackTitle: String,
    val speaker: String,
    val startSec: Double,
    val zhText: String,
    val srcText: String
)

/**
 * 离线字幕库速查器：直接只读查询本地已安装的 radio / music / npc / police SQLite 库。
 * 用于快速确认“某句台词/某首歌到底在不在字幕包里”，以及离线查电台歌单。
 */
class OfflineLibrarySearcher(private val context: Context) {

    private val packMeta = listOf(
        "radio" to "电台",
        "music" to "音乐",
        "npc" to "路人",
        "police" to "警用"
    )

    suspend fun search(
        query: String,
        packFilter: String? = null,
        limit: Int = 80
    ): List<OfflineSearchHit> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val like = "%$trimmed%"
        val results = ArrayList<OfflineSearchHit>(limit)
        val targets = if (packFilter.isNullOrBlank()) packMeta else packMeta.filter { it.first == packFilter }

        for ((packId, packLabel) in targets) {
            if (results.size >= limit) break
            val dbFile = File(context.filesDir, "packs/$packId/subtitles.sqlite")
            if (!dbFile.exists() || dbFile.length() == 0L) continue
            val remain = limit - results.size
            runCatching {
                SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    val hasCanon = db.rawQuery(
                        "SELECT 1 FROM pragma_table_info('tracks') WHERE name='canon_id'",
                        null
                    ).use { it.moveToFirst() }

                    if (hasCanon) {
                        val sql = """
                            SELECT a, src, zh, speaker
                            FROM cue
                            WHERE zh LIKE ? OR src LIKE ? OR speaker LIKE ?
                            LIMIT ?
                        """.trimIndent()
                        db.rawQuery(sql, arrayOf(like, like, like, remain.toString())).use { c ->
                            while (c.moveToNext()) {
                                results.add(
                                    OfflineSearchHit(
                                        packId = packId,
                                        packLabel = packLabel,
                                        station = "警用电台",
                                        trackTitle = "警用调度语料",
                                        speaker = c.getString(3) ?: "",
                                        startSec = c.getDouble(0),
                                        srcText = c.getString(1) ?: "",
                                        zhText = c.getString(2) ?: ""
                                    )
                                )
                            }
                        }
                    } else {
                        val sql = """
                            SELECT c.a, c.src, c.zh, c.speaker, t.title, t.station_zh, t.station_en
                            FROM cue c
                            LEFT JOIN tracks t ON c.n = t.n
                            WHERE c.zh LIKE ? OR c.src LIKE ? OR c.speaker LIKE ?
                               OR t.title LIKE ? OR t.station_zh LIKE ? OR t.station_en LIKE ?
                            LIMIT ?
                        """.trimIndent()
                        db.rawQuery(
                            sql,
                            arrayOf(like, like, like, like, like, like, remain.toString())
                        ).use { c ->
                            while (c.moveToNext()) {
                                val stZh = c.getString(5) ?: ""
                                val stEn = c.getString(6) ?: ""
                                val station = when {
                                    stZh.isNotBlank() && stEn.isNotBlank() -> "$stZh · $stEn"
                                    stZh.isNotBlank() -> stZh
                                    else -> stEn
                                }
                                results.add(
                                    OfflineSearchHit(
                                        packId = packId,
                                        packLabel = packLabel,
                                        station = station,
                                        trackTitle = c.getString(4) ?: "",
                                        speaker = c.getString(3) ?: "",
                                        startSec = c.getDouble(0),
                                        srcText = c.getString(1) ?: "",
                                        zhText = c.getString(2) ?: ""
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        results
    }
}
