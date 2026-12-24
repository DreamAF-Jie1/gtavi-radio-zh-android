package com.gtaviradio.subtitles.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * 字幕包 / 警情 HUD 库热更新导入器：
 * 支持直接从平板选择：
 *  1) 单个 police-hud-pack.sqlite（热更新警情状态卡库）
 *  2) base_packs.zip / increment-*.zip / 含 radio|music|npc|hud 的压缩包（按白名单原子覆盖本地目录）
 */
class PackUpdater(private val context: Context) {

    private val allowedPackIds = setOf("radio", "music", "npc")
    private val allowedPackFiles = setOf("fp_index.bin", "subtitles.sqlite", "manifest.json", "conversations.bin")

    suspend fun importUpdate(uri: Uri, onProgress: (String) -> Unit): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri).lowercase()
            if (displayName.endsWith(".sqlite") || displayName.endsWith(".db")) {
                onProgress("正在导入警情 HUD 数据库…")
                val hudDir = File(context.filesDir, "hud").apply { mkdirs() }
                val dest = File(hudDir, "police-hud-pack.sqlite")
                val tmp = File(hudDir, "police-hud-pack.sqlite.tmp")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val header = ByteArray(16)
                    val read = input.read(header)
                    if (read < 16 || String(header, 0, 15, Charsets.US_ASCII) != "SQLite format 3") {
                        error("所选文件不是有效的 SQLite 数据库")
                    }
                    FileOutputStream(tmp).use { out ->
                        out.write(header, 0, read)
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                    }
                } ?: error("无法读取所选文件")
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) error("写入警情库失败")
                return@runCatching "警情 HUD 数据库已更新（${dest.length() / (1024 * 1024)} MB）"
            }

            // ZIP 压缩包：按白名单识别 radio/music/npc 与 police-hud-pack.sqlite
            val updatedItems = LinkedHashSet<String>()
            val buf = ByteArray(256 * 1024)
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) {
                            zis.closeEntry()
                            continue
                        }
                        val normPath = entry.name.replace('\\', '/').trimStart('/')
                        val segments = normPath.split('/').filter { it.isNotEmpty() }
                        val fileName = segments.lastOrNull() ?: ""

                        var destFile: File? = null
                        var label = ""

                        if (fileName == "police-hud-pack.sqlite") {
                            val hudDir = File(context.filesDir, "hud").apply { mkdirs() }
                            destFile = File(hudDir, "police-hud-pack.sqlite")
                            label = "警情 HUD 库"
                        } else if (fileName in allowedPackFiles) {
                            val packId = segments.dropLast(1).lastOrNull { it in allowedPackIds }
                            if (packId != null) {
                                val packDir = File(context.filesDir, "packs/$packId").apply { mkdirs() }
                                destFile = File(packDir, fileName)
                                label = "$packId/$fileName"
                            }
                        }

                        if (destFile != null) {
                            onProgress("正在更新 $label …")
                            val tmp = File(destFile.parentFile, destFile.name + ".tmp")
                            FileOutputStream(tmp).use { out ->
                                while (true) {
                                    val n = zis.read(buf)
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                }
                            }
                            if (destFile.exists()) destFile.delete()
                            if (tmp.renameTo(destFile)) {
                                updatedItems.add(label)
                            } else {
                                tmp.delete()
                            }
                        }
                        zis.closeEntry()
                    }
                }
            } ?: error("无法打开所选压缩包")

            if (updatedItems.isEmpty()) {
                error("压缩包内未找到可更新的字幕库（radio/music/npc）或 police-hud-pack.sqlite")
            }
            "热更新完成，共替换 ${updatedItems.size} 项（${updatedItems.take(4).joinToString("、")}）"
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) ?: "" else ""
            } ?: ""
        }.getOrDefault(uri.lastPathSegment ?: "")
    }
}
