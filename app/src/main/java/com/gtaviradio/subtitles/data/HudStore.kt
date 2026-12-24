package com.gtaviradio.subtitles.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.Inflater

data class PoliceEffectItem(
    val target: String,
    val values: JSONObject
)

/**
 * 警情效果库（hud/police-hud-pack.sqlite）只读查询器。
 * 表结构与 iOS 端及 Veyra 生成端完全一致：
 *   effects(id, z=zlib(JSON))
 *   map(h=FNV1a64(规范化台词), eid)
 */
class HudStore private constructor(private val db: SQLiteDatabase) {
    private val cache = object : LinkedHashMap<Long, List<PoliceEffectItem>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<PoliceEffectItem>>?): Boolean {
            return size > 512
        }
    }

    @Synchronized
    fun effectsFor(text: String): List<PoliceEffectItem> {
        if (text.isBlank()) return emptyList()
        val key = fnv1a64(normalize(text))
        cache[key]?.let { return it }
        val loaded = loadFromDb(key)
        cache[key] = loaded
        return loaded
    }

    private fun loadFromDb(key: Long): List<PoliceEffectItem> {
        return try {
            db.rawQuery(
                "SELECT e.z FROM map m JOIN effects e ON e.id = m.eid WHERE m.h = ? LIMIT 1",
                arrayOf(key.toString())
            ).use { cursor ->
                if (!cursor.moveToFirst()) return emptyList()
                val blob = cursor.getBlob(0) ?: return emptyList()
                val jsonText = inflateZlib(blob) ?: return emptyList()
                val root = JSONObject(jsonText)
                val arr: JSONArray = root.optJSONArray("e") ?: return emptyList()
                val out = ArrayList<PoliceEffectItem>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val target = obj.optString("target", "")
                    val values = obj.optJSONObject("values") ?: continue
                    if (target.isNotEmpty()) {
                        out.add(PoliceEffectItem(target, values))
                    }
                }
                out
            }
        } catch (e: Exception) {
            Log.w(TAG, "query effects failed: ${e.message}")
            emptyList()
        }
    }

    fun close() {
        runCatching { db.close() }
    }

    companion object {
        private const val TAG = "HudStore"
        const val ASSET_PATH = "hud/police-hud-pack.sqlite"
        const val RELATIVE_PATH = "hud/police-hud-pack.sqlite"

        /**
         * 优先从 filesDir/hud/police-hud-pack.sqlite 打开；
         * 如果本地没有但 APK assets 里打包了该文件，则流式释放出来；
         * 缺失或损坏时返回 null，不影响主字幕功能。
         */
        fun openIfAvailable(context: Context): HudStore? {
            return try {
                val targetFile = File(context.filesDir, RELATIVE_PATH)
                if (!targetFile.exists() || targetFile.length() == 0L) {
                    val extracted = tryExtractFromAssets(context, targetFile)
                    if (!extracted) return null
                }
                if (!targetFile.exists() || targetFile.length() == 0L) return null
                val db = SQLiteDatabase.openDatabase(
                    targetFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
                Log.i(TAG, "HUD pack opened: ${targetFile.absolutePath} (${targetFile.length() / (1024 * 1024)} MB)")
                HudStore(db)
            } catch (e: Exception) {
                Log.w(TAG, "HUD pack unavailable: ${e.message}")
                null
            }
        }

        private fun tryExtractFromAssets(context: Context, destFile: File): Boolean {
            return try {
                val exists = runCatching {
                    context.assets.open(ASSET_PATH).use { true }
                }.getOrDefault(false)
                if (!exists) return false
                destFile.parentFile?.mkdirs()
                val tmp = File(destFile.parentFile, destFile.name + ".tmp")
                context.assets.open(ASSET_PATH).use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                        }
                    }
                }
                if (destFile.exists()) destFile.delete()
                tmp.renameTo(destFile)
            } catch (e: Exception) {
                Log.w(TAG, "Failed extracting HUD pack: ${e.message}")
                false
            }
        }

        /** 与生成端及 iOS 端一致的文本规范化：小写、仅保留字母数字与中文、压缩空白。 */
        fun normalize(text: String): String {
            val sb = StringBuilder(text.length)
            var pendingSpace = false
            for (ch in text.lowercase()) {
                val code = ch.code
                val isAlnumOrCjk = (code in 97..122) || (code in 48..57) || (code in 0x4E00..0x9FFF)
                if (isAlnumOrCjk) {
                    if (pendingSpace && sb.isNotEmpty()) sb.append(' ')
                    pendingSpace = false
                    sb.append(ch)
                } else {
                    pendingSpace = true
                }
            }
            return sb.toString()
        }

        /** FNV-1a 64-bit hash（返回有符号 Long 位模式，与 SQLite INTEGER 一致）。 */
        fun fnv1a64(text: String): Long {
            var h = -3750763034362895579L // 0xcbf29ce484222325UL
            val bytes = text.toByteArray(Charsets.UTF_8)
            for (b in bytes) {
                h = h xor (b.toLong() and 0xFFL)
                h *= 1099511628211L // 0x100000001b3UL
            }
            return h
        }

        private fun inflateZlib(data: ByteArray): String? {
            if (data.size <= 2) return null
            val inflater = Inflater(false)
            return try {
                inflater.setInput(data)
                val out = ByteArrayOutputStream(maxOf(1024, data.size * 4))
                val buf = ByteArray(2048)
                while (!inflater.finished() && out.size() < (1 shl 20)) {
                    val count = inflater.inflate(buf)
                    if (count > 0) {
                        out.write(buf, 0, count)
                    } else if (inflater.needsInput() || inflater.needsDictionary()) {
                        break
                    }
                }
                if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            } catch (_: Exception) {
                null
            } finally {
                inflater.end()
            }
        }
    }
}
