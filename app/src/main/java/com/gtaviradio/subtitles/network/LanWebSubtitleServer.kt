package com.gtaviradio.subtitles.network

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.gtaviradio.subtitles.audio.EngineState
import com.gtaviradio.subtitles.audio.SubtitleUiState
import com.gtaviradio.subtitles.data.LanguageMode
import com.gtaviradio.subtitles.data.StationMediaCatalog
import com.gtaviradio.subtitles.data.SubtitleSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

data class LanWebServerState(
    val running: Boolean = false,
    val port: Int = LanWebSubtitleServer.DEFAULT_PORT,
    val urls: List<String> = emptyList(),
    val clientCount: Int = 0,
    val error: String? = null
)

/**
 * 局域网网页副屏 2.0 + 电脑浏览器拖拽热更新 + 排障音频下载服务：
 *  - GET  /                  实时双栏副屏（同步字幕、52 张高清台标、警情 HUD 卡、警用 3 条滚屏，支持 ?transparent=1 给 OBS 叠加）
 *  - GET  /events            SSE 实时推送流
 *  - GET  /api/state         当前状态 JSON 快照
 *  - GET  /logos/<name>.png  电台台标与警徽静态资源
 *  - GET  /upload            电脑浏览器拖拽热更新 & 排障抓包下载页
 *  - POST /api/upload?filename=...  原始二进制流式接收 zip/sqlite 并触发免重装热更新
 *  - GET  /api/captures      列出最近抓取的 10 秒排障音频与日志
 *  - GET  /captures/<file>   下载指定排障 WAV / 日志文件
 */
class LanWebSubtitleServer(private val appContext: Context) {
    companion object {
        private const val TAG = "LanWebSubtitles"
        const val DEFAULT_PORT = 18766
        private val FALLBACK_PORTS = intArrayOf(18766, 18767, 18768, 18769, 18770)
        private val SAFE_LOGO_REGEX = Regex("^[a-z0-9_-]+\\.png$")
        private val SAFE_CAPTURE_REGEX = Regex("^clip_[0-9_]+\\.(wav|txt)$")
    }

    private val _state = MutableStateFlow(LanWebServerState())
    val state: StateFlow<LanWebServerState> = _state.asStateFlow()

    private val lock = Any()
    private var serverJob: Job? = null
    private var collectorJob: Job? = null
    private var heartbeatJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private val sseClients = CopyOnWriteArrayList<SseClient>()
    @Volatile
    private var uploadHandler: (suspend (File, String) -> Result<String>)? = null

    @Volatile
    private var latestPayloadJson: String = buildPayloadJson(SubtitleUiState(), SubtitleSettings())

    private class SseClient(val socket: Socket, val out: OutputStream) {
        @Synchronized
        fun writeEvent(text: String): Boolean {
            return try {
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun closeQuietly() {
            runCatching { out.close() }
            runCatching { socket.close() }
        }
    }

    fun start(
        scope: CoroutineScope,
        uiStates: Flow<SubtitleUiState>,
        settingsFlow: Flow<SubtitleSettings>,
        onHotUpdateUploaded: (suspend (File, String) -> Result<String>)? = null
    ) {
        synchronized(lock) {
            stopLocked()
            uploadHandler = onHotUpdateUploaded
            val sock = bindAvailableSocket()
            if (sock == null) {
                _state.value = LanWebServerState(
                    running = false,
                    error = "无法绑定局域网端口 (${FALLBACK_PORTS.joinToString()})"
                )
                return
            }
            serverSocket = sock
            val port = sock.localPort
            val urls = discoverLocalUrls(port)
            _state.value = LanWebServerState(
                running = true,
                port = port,
                urls = urls,
                clientCount = 0,
                error = null
            )

            collectorJob = scope.launch(Dispatchers.Default) {
                combine(uiStates, settingsFlow) { ui, cfg ->
                    buildPayloadJson(ui, cfg)
                }.collect { json ->
                    if (json != latestPayloadJson) {
                        latestPayloadJson = json
                        broadcastEvent("data: $json\n\n")
                    }
                }
            }

            heartbeatJob = scope.launch(Dispatchers.IO) {
                while (isActive) {
                    delay(5000L)
                    if (sseClients.isNotEmpty()) {
                        broadcastEvent(": ping\n\n")
                    }
                    val currentUrls = discoverLocalUrls(port)
                    val cur = _state.value
                    if (cur.running && cur.urls != currentUrls) {
                        _state.value = cur.copy(urls = currentUrls)
                    }
                }
            }

            serverJob = scope.launch(Dispatchers.IO) {
                Log.i(TAG, "LAN web subtitle server 2.0 listening on port $port: $urls")
                while (isActive && !sock.isClosed) {
                    try {
                        val client = sock.accept()
                        launch(Dispatchers.IO) { handleClient(client) }
                    } catch (e: Throwable) {
                        if (isActive && !sock.isClosed) {
                            Log.w(TAG, "Accept error: ${e.message}")
                        }
                        break
                    }
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        collectorJob?.cancel()
        collectorJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        serverJob?.cancel()
        serverJob = null
        uploadHandler = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        for (c in sseClients) {
            c.closeQuietly()
        }
        sseClients.clear()
        _state.value = LanWebServerState(running = false)
    }

    private fun bindAvailableSocket(): ServerSocket? {
        for (p in FALLBACK_PORTS) {
            val s = runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(p))
                }
            }.getOrNull()
            if (s != null) return s
        }
        return null
    }

    private fun readLineCrlf(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString("UTF-8")
            }
            if (b == '\n'.code) {
                val arr = baos.toByteArray()
                val len = if (prev == '\r'.code && arr.isNotEmpty()) arr.size - 1 else arr.size
                return String(arr, 0, len, Charsets.UTF_8)
            }
            baos.write(b)
            prev = b
            if (baos.size() > 16384) return baos.toString("UTF-8")
        }
    }

    private fun handleClient(socket: Socket) {
        var keepOpen = false
        try {
            socket.soTimeout = 15000
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream(), 64 * 1024)
            val requestLine = readLineCrlf(input) ?: return
            val headersMap = HashMap<String, String>()
            while (true) {
                val line = readLineCrlf(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val k = line.substring(0, colon).trim().lowercase(Locale.US)
                    val v = line.substring(colon + 1).trim()
                    headersMap[k] = v
                }
            }

            val parts = requestLine.split(' ')
            val method = parts.getOrNull(0)?.uppercase(Locale.US) ?: "GET"
            val rawTarget = parts.getOrNull(1) ?: "/"
            val path = rawTarget.substringBefore('?')
            val query = rawTarget.substringAfter('?', "")
            val out = socket.getOutputStream()

            if (method == "OPTIONS") {
                sendSimpleResponse(out, "204 No Content", "text/plain", "")
                return
            }

            if (method == "POST" && path == "/api/upload") {
                handleUploadPost(socket, input, out, headersMap, query)
                return
            }

            if (method != "GET" && method != "HEAD") {
                sendSimpleResponse(out, "405 Method Not Allowed", "text/plain; charset=utf-8", "Method Not Allowed")
                return
            }

            when {
                path == "/" || path == "/index.html" -> {
                    val body = if (method == "HEAD") "" else INDEX_HTML
                    sendSimpleResponse(out, "200 OK", "text/html; charset=utf-8", body)
                }
                path == "/upload" || path == "/upload.html" -> {
                    val body = if (method == "HEAD") "" else UPLOAD_HTML
                    sendSimpleResponse(out, "200 OK", "text/html; charset=utf-8", body)
                }
                path == "/api/state" -> {
                    val body = if (method == "HEAD") "" else latestPayloadJson
                    sendSimpleResponse(out, "200 OK", "application/json; charset=utf-8", body)
                }
                path == "/api/captures" -> {
                    val body = if (method == "HEAD") "" else listCapturesJson()
                    sendSimpleResponse(out, "200 OK", "application/json; charset=utf-8", body)
                }
                path.startsWith("/logos/") -> {
                    val name = path.removePrefix("/logos/")
                    if (!SAFE_LOGO_REGEX.matches(name)) {
                        sendSimpleResponse(out, "404 Not Found", "text/plain", "Not Found")
                        return
                    }
                    val bytes = runCatching {
                        appContext.assets.open("logos/$name").use { it.readBytes() }
                    }.getOrNull()
                    if (bytes == null) {
                        sendSimpleResponse(out, "404 Not Found", "text/plain", "Not Found")
                    } else {
                        sendBinaryResponse(
                            out = out,
                            status = "200 OK",
                            contentType = "image/png",
                            bytes = if (method == "HEAD") ByteArray(0) else bytes,
                            declaredLength = bytes.size.toLong(),
                            cacheControl = "public, max-age=86400"
                        )
                    }
                }
                path.startsWith("/captures/") -> {
                    val name = path.removePrefix("/captures/")
                    if (!SAFE_CAPTURE_REGEX.matches(name)) {
                        sendSimpleResponse(out, "404 Not Found", "text/plain", "Not Found")
                        return
                    }
                    val file = File(File(appContext.filesDir, "captures"), name)
                    if (!file.exists() || !file.isFile) {
                        sendSimpleResponse(out, "404 Not Found", "text/plain", "Not Found")
                        return
                    }
                    val mime = if (name.endsWith(".wav")) "audio/wav" else "text/plain; charset=utf-8"
                    val headers = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: $mime\r\n")
                        append("Content-Length: ${file.length()}\r\n")
                        append("Content-Disposition: attachment; filename=\"$name\"\r\n")
                        append("Access-Control-Allow-Origin: *\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.UTF_8))
                    if (method != "HEAD") {
                        FileInputStream(file).use { fis ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = fis.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                            }
                        }
                    }
                    out.flush()
                }
                path == "/events" -> {
                    socket.soTimeout = 0
                    val headers = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: text/event-stream; charset=utf-8\r\n")
                        append("Cache-Control: no-cache, no-store\r\n")
                        append("Connection: keep-alive\r\n")
                        append("Access-Control-Allow-Origin: *\r\n")
                        append("\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.UTF_8))
                    out.flush()
                    val client = SseClient(socket, out)
                    if (client.writeEvent("retry: 2000\ndata: $latestPayloadJson\n\n")) {
                        sseClients.add(client)
                        updateClientCount()
                        keepOpen = true
                    } else {
                        client.closeQuietly()
                    }
                }
                path == "/favicon.ico" -> {
                    sendSimpleResponse(out, "204 No Content", "text/plain", "")
                }
                else -> {
                    sendSimpleResponse(out, "404 Not Found", "text/plain; charset=utf-8", "Not Found")
                }
            }
        } catch (_: Throwable) {
            // Client closed or timed out
        } finally {
            if (!keepOpen) {
                runCatching { socket.close() }
            }
        }
    }

    private fun handleUploadPost(
        socket: Socket,
        input: BufferedInputStream,
        out: OutputStream,
        headers: Map<String, String>,
        query: String
    ) {
        val handler = uploadHandler
        if (handler == null) {
            sendSimpleResponse(
                out,
                "503 Service Unavailable",
                "application/json; charset=utf-8",
                JSONObject().put("ok", false).put("message", "当前未启用热更新接收器").toString()
            )
            return
        }
        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
        if (contentLength <= 0L) {
            sendSimpleResponse(
                out,
                "400 Bad Request",
                "application/json; charset=utf-8",
                JSONObject().put("ok", false).put("message", "缺少有效文件内容 (Content-Length)").toString()
            )
            return
        }
        val rawFileName = parseQueryParam(query, "filename")
            ?: headers["x-filename"]
            ?: "update.zip"
        val cleanName = rawFileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "update.zip" }

        socket.soTimeout = 120_000
        val tmpFile = File(appContext.cacheDir, "lan_upload_${System.currentTimeMillis()}.tmp")
        try {
            var remaining = contentLength
            val buf = ByteArray(128 * 1024)
            FileOutputStream(tmpFile).use { fos ->
                while (remaining > 0L) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val n = input.read(buf, 0, toRead)
                    if (n <= 0) break
                    fos.write(buf, 0, n)
                    remaining -= n
                }
            }
            if (remaining > 0L) {
                sendSimpleResponse(
                    out,
                    "400 Bad Request",
                    "application/json; charset=utf-8",
                    JSONObject().put("ok", false).put("message", "文件传输中断，请重试").toString()
                )
                return
            }
            val res = runBlocking { handler(tmpFile, cleanName) }
            if (res.isSuccess) {
                val msg = res.getOrDefault("热更新成功")
                sendSimpleResponse(
                    out,
                    "200 OK",
                    "application/json; charset=utf-8",
                    JSONObject().put("ok", true).put("message", msg).toString()
                )
            } else {
                val err = res.exceptionOrNull()?.message ?: "热更新失败"
                sendSimpleResponse(
                    out,
                    "400 Bad Request",
                    "application/json; charset=utf-8",
                    JSONObject().put("ok", false).put("message", err).toString()
                )
            }
        } catch (t: Throwable) {
            sendSimpleResponse(
                out,
                "500 Internal Server Error",
                "application/json; charset=utf-8",
                JSONObject().put("ok", false).put("message", t.message ?: "上传异常").toString()
            )
        } finally {
            runCatching { tmpFile.delete() }
        }
    }

    private fun parseQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        for (pair in query.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == key) {
                return runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull()
            }
        }
        return null
    }

    private fun listCapturesJson(): String {
        val dir = File(appContext.filesDir, "captures")
        val arr = JSONArray()
        val files = dir.listFiles()?.filter { it.isFile && SAFE_CAPTURE_REGEX.matches(it.name) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
        for (f in files) {
            arr.put(
                JSONObject()
                    .put("name", f.name)
                    .put("size", f.length())
                    .put("modifiedMs", f.lastModified())
                    .put("url", "/captures/${f.name}")
            )
        }
        return JSONObject().put("files", arr).toString()
    }

    private fun broadcastEvent(payload: String) {
        var removed = false
        for (client in sseClients) {
            if (!client.writeEvent(payload)) {
                sseClients.remove(client)
                client.closeQuietly()
                removed = true
            }
        }
        if (removed) updateClientCount()
    }

    private fun updateClientCount() {
        val cur = _state.value
        val n = sseClients.size
        if (cur.clientCount != n) {
            _state.value = cur.copy(clientCount = n)
        }
    }

    private fun sendSimpleResponse(out: OutputStream, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        sendBinaryResponse(out, status, contentType, bytes, bytes.size.toLong(), "no-store")
    }

    private fun sendBinaryResponse(
        out: OutputStream,
        status: String,
        contentType: String,
        bytes: ByteArray,
        declaredLength: Long,
        cacheControl: String
    ) {
        val headers = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: $declaredLength\r\n")
            append("Cache-Control: $cacheControl\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, X-Filename\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        if (bytes.isNotEmpty()) {
            out.write(bytes)
        }
        out.flush()
    }

    private fun discoverLocalUrls(port: Int): List<String> {
        val list = ArrayList<Pair<Int, String>>()
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val ifName = iface.name.lowercase(Locale.US)
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val priority = when {
                            ifName.startsWith("wlan") && ip.startsWith("192.168.") -> 0
                            ifName.startsWith("wlan") -> 1
                            ip.startsWith("192.168.") -> 2
                            else -> 3
                        }
                        list.add(priority to "http://$ip:$port")
                    }
                }
            }
        }
        return list.sortedBy { it.first }.map { it.second }.distinct()
    }

    private fun buildPayloadJson(ui: SubtitleUiState, settings: SubtitleSettings): String {
        val running = ui.isRunning
        val locked = running && ui.engineState == EngineState.LOCKED
        val zh = if (!locked) "" else when (settings.languageMode) {
            LanguageMode.BILINGUAL, LanguageMode.ZH_ONLY -> ui.zhText
            LanguageMode.EN_ONLY -> ui.srcText
        }
        val src = if (!locked) "" else when (settings.languageMode) {
            LanguageMode.BILINGUAL -> ui.srcText
            LanguageMode.ZH_ONLY, LanguageMode.EN_ONLY -> ""
        }
        val colorHex = resolveColorHex(ui.packId, settings)
        val typeLabel = when (ui.packId) {
            "radio" -> "电台"
            "music" -> "音乐"
            "npc" -> "NPC"
            "police" -> "警用"
            else -> ""
        }

        val visual = if (ui.packId.isNotBlank()) {
            StationMediaCatalog.resolveStationVisual(
                context = appContext,
                packId = ui.packId,
                stationEn = ui.stationEn,
                stationZh = ui.stationZh,
                trackTitle = ui.trackTitle,
                policeAgency = ui.policeAgency
            )
        } else null
        val logoUrl = visual?.logoAsset?.let { "/logos/$it.png" } ?: ""

        val policeFeedArr = JSONArray()
        for (line in ui.policeFeed.take(3)) {
            policeFeedArr.put(
                JSONObject()
                    .put("speaker", StationMediaCatalog.localizedSpeaker(line.speaker))
                    .put("zh", if (settings.languageMode != LanguageMode.EN_ONLY) line.zhText else "")
                    .put("src", if (settings.languageMode != LanguageMode.ZH_ONLY) line.srcText else "")
            )
        }

        val hudJson = JSONObject()
        val hud = ui.policeHud
        if (settings.showPoliceHudCard && hud != null && hud.hasContent) {
            val nowMs = SystemClock.elapsedRealtime()
            val remainSec = if (hud.cardExpireAtMs > 0L) ((hud.cardExpireAtMs - nowMs) / 1000L).coerceAtLeast(0L) else 0L
            hudJson
                .put("visible", true)
                .put("headline", hud.headline)
                .put("isAlert", hud.isAlert)
                .put("isLost", hud.visualState == "lost" || hud.visualState == "visual_lost")
                .put("location", hud.location)
                .put("threatLabel", hud.threatLabel)
                .put("suspectTitle", hud.suspectTitle)
                .put("suspectBody", hud.suspectBody)
                .put("clothing", JSONArray(hud.rightColumnClothing))
                .put("vehicle", hud.vehicle)
                .put("destination", hud.destination)
                .put("units", JSONArray(hud.units.map { if (it.stage.isNotEmpty()) "${it.unit} ${it.stage}" else it.unit }))
                .put("bannerAlert", hud.bannerAlert)
                .put("remainSec", remainSec)
        } else {
            hudJson.put("visible", false)
        }

        return JSONObject()
            .put("running", running)
            .put("engineState", ui.engineState.name)
            .put("status", ui.statusMessage)
            .put("packId", ui.packId)
            .put("typeLabel", typeLabel)
            .put("station", visual?.titleZh?.ifBlank { ui.stationName } ?: ui.stationName)
            .put("stationEn", visual?.titleEn ?: ui.stationEn)
            .put("logoUrl", logoUrl)
            .put("speaker", if (locked && settings.showSpeakerTag) StationMediaCatalog.localizedSpeaker(ui.speaker) else "")
            .put("zh", zh)
            .put("src", src)
            .put("color", colorHex)
            .put("stroke", settings.strokeEnabled)
            .put("policeFeed", policeFeedArr)
            .put("policeHud", hudJson)
            .toString()
    }

    private fun resolveColorHex(packId: String, settings: SubtitleSettings): String {
        if (!settings.enableTypeColors) {
            val rgb = (settings.textColorArgb and 0xFFFFFFL).toInt()
            return String.format("#%06X", rgb)
        }
        return when (packId) {
            "radio" -> "#FFFFFF"
            "music" -> "#FFE082"
            "npc" -> "#80F2C2"
            "police" -> "#60D5FF"
            else -> String.format("#%06X", (settings.textColorArgb and 0xFFFFFFL).toInt())
        }
    }
}

private const val INDEX_HTML = """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<title>GTA VI 实时字幕副屏 2.0</title>
<style>
  :root { --bg: #05070c; --size: 38px; --sub: 25px; --fg: #ffffff; }
  * { box-sizing: border-box; }
  html, body {
    margin: 0; padding: 0; width: 100%; height: 100%;
    background: var(--bg); color: var(--fg);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    overflow: hidden; user-select: none;
  }
  body.transparent { background: transparent !important; }
  body.minimal .left-col { display: none !important; }
  .stage {
    width: 100%; height: 100%; display: flex; gap: 28px;
    padding: 24px 32px; align-items: stretch;
  }
  .left-col {
    width: 340px; flex-shrink: 0; display: flex; flex-direction: column;
    justify-content: center; align-items: center; gap: 20px;
  }
  .left-col.has-hud { justify-content: flex-start; }
  .left-col.empty { display: none; }
  .hud-card {
    width: 100%; background: rgba(5, 8, 10, 0.84);
    border: 1px solid rgba(255,255,255,0.28); border-radius: 14px;
    padding: 13px 16px; display: none; flex-direction: column; gap: 8px;
  }
  .hud-card.show { display: flex; }
  .hud-card.alert { border-color: rgba(237, 41, 57, 0.72); }
  .hud-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; font-weight: 700; font-size: 16px; }
  .hud-sec { font-size: 12px; color: #94a3b8; font-weight: 500; }
  .hud-div { height: 1px; background: rgba(255,255,255,0.14); }
  .hud-row { display: flex; justify-content: space-between; gap: 10px; font-size: 13px; color: #cbd5e1; }
  .hud-cols { display: flex; gap: 12px; font-size: 12.5px; }
  .hud-col { flex: 1; }
  .hud-col-title { color: #fff; font-weight: 600; margin-bottom: 4px; }
  .hud-cloth { color: #d9cfae; line-height: 1.45; }
  .hud-threat {
    display: inline-block; padding: 2px 7px; border-radius: 4px; font-size: 12px;
    background: rgba(119, 24, 24, 0.65); border: 1px solid rgba(237, 41, 57, 0.65); color: #fff;
  }
  .hud-banner {
    background: rgba(155, 28, 36, 0.85); border: 1px solid #ed2939;
    border-radius: 6px; padding: 6px 10px; text-align: center;
    font-size: 13px; font-weight: 700; color: #fff;
  }
  .station-box { display: none; flex-direction: column; align-items: center; text-align: center; margin: auto 0; }
  .station-box.show { display: flex; }
  .station-logo {
    width: 156px; height: 156px; object-fit: contain; border-radius: 20px;
    background: rgba(255,255,255,0.04); padding: 8px; margin-bottom: 12px;
  }
  .station-zh { font-size: 19px; font-weight: 700; color: #fff; }
  .station-en { font-size: 13px; color: rgba(255,255,255,0.56); margin-top: 3px; }
  .main-col {
    flex: 1; display: flex; flex-direction: column;
    align-items: center; justify-content: center; text-align: center; gap: 16px; min-width: 0;
  }
  .police-feed { width: 100%; max-width: 920px; display: none; flex-direction: column; gap: 8px; text-align: left; }
  .police-feed.show { display: flex; }
  .pf-item { padding: 4px 14px; opacity: 0.56; font-size: 17px; color: #7fa6bd; }
  .pf-item.latest {
    opacity: 1; background: rgba(8, 20, 33, 0.82); border: 1px solid rgba(56, 189, 248, 0.45);
    border-left: 4px solid #38bdf8; border-radius: 12px; padding: 12px 18px; color: #f3fbff;
  }
  .pf-tag { font-size: 12px; font-weight: 700; color: #38bdf8; margin-bottom: 4px; }
  .pf-zh { font-size: calc(var(--size) * 0.78); font-weight: 700; line-height: 1.28; }
  .pf-src { font-size: calc(var(--sub) * 0.78); color: #b5e3fa; margin-top: 3px; }
  .sub-area { width: 100%; max-width: 980px; }
  .meta { display: inline-flex; align-items: center; gap: 8px; font-size: 14px; color: rgba(255,255,255,0.65); margin-bottom: 10px; }
  .badge { display: inline-block; padding: 2px 9px; border-radius: 999px; font-size: 12px; font-weight: 700; color: #0b0f17; background: var(--fg); }
  .badge:empty { display: none; }
  .speaker { font-size: calc(var(--size) * 0.54); color: #ff85b3; font-weight: 600; margin-bottom: 6px; }
  .speaker:empty { display: none; }
  .zh { font-size: var(--size); font-weight: 700; line-height: 1.3; color: var(--fg); word-break: break-word; }
  .src { font-size: var(--sub); line-height: 1.35; margin-top: 8px; color: var(--fg); opacity: 0.82; word-break: break-word; }
  .src:empty { display: none; }
  .stroke { text-shadow: 0 2px 8px rgba(0,0,0,0.95), 0 0 3px #000, 1px 1px 0 #000, -1px -1px 0 #000; }
  .idle { font-size: 18px; color: rgba(255,255,255,0.34); }
  .toolbar {
    position: fixed; top: 14px; right: 16px; display: flex; align-items: center; gap: 8px;
    background: rgba(16, 21, 31, 0.84); border: 1px solid rgba(255,255,255,0.14);
    padding: 6px 10px; border-radius: 999px; backdrop-filter: blur(8px); transition: opacity .45s ease;
  }
  .toolbar.hidden { opacity: 0; pointer-events: none; }
  .dot { width: 8px; height: 8px; border-radius: 50%; background: #fbbf24; }
  .dot.ok { background: #34d399; }
  .dot.err { background: #f87171; }
  .btn {
    border: 0; background: rgba(255,255,255,0.12); color: #fff; text-decoration: none;
    padding: 4px 10px; border-radius: 999px; font-size: 12px; cursor: pointer;
  }
  .btn:hover { background: rgba(255,255,255,0.24); }
</style>
</head>
<body>
<div class="toolbar" id="toolbar">
  <span class="dot" id="dot"></span>
  <span id="conn" style="font-size:12px;color:#cbd5e1;">连接中</span>
  <button class="btn" onclick="adjSize(-4)">A-</button>
  <button class="btn" onclick="adjSize(4)">A+</button>
  <button class="btn" onclick="toggleTrans()">OBS透明</button>
  <button class="btn" onclick="toggleMinimal()">精简</button>
  <button class="btn" onclick="toggleFs()">全屏</button>
  <a class="btn" href="/upload" target="_blank">拖拽热更新</a>
</div>
<div class="stage">
  <div class="left-col empty" id="leftCol">
    <div class="hud-card" id="hudCard"></div>
    <div class="station-box" id="stationBox">
      <img class="station-logo" id="stationLogo" src="" alt="" />
      <div class="station-zh" id="stationZh"></div>
      <div class="station-en" id="stationEn"></div>
    </div>
  </div>
  <div class="main-col">
    <div class="police-feed" id="policeFeed"></div>
    <div class="sub-area" id="subArea">
      <div class="meta"><span class="badge" id="badge"></span><span id="station"></span></div>
      <div class="speaker" id="speaker"></div>
      <div class="zh stroke" id="zh"></div>
      <div class="src stroke" id="src"></div>
      <div class="idle" id="idle">等待平板端实时识别...</div>
    </div>
  </div>
</div>
<script>
const $ = id => document.getElementById(id);
let fontSize = parseInt(localStorage.getItem('gs_size') || '38', 10);
if (isNaN(fontSize) || fontSize < 18 || fontSize > 84) fontSize = 38;
function applySize() {
  document.documentElement.style.setProperty('--size', fontSize + 'px');
  document.documentElement.style.setProperty('--sub', Math.round(fontSize * 0.68) + 'px');
}
function adjSize(d) { fontSize = Math.max(18, Math.min(84, fontSize + d)); localStorage.setItem('gs_size', String(fontSize)); applySize(); bumpBar(); }
function toggleTrans() { document.body.classList.toggle('transparent'); bumpBar(); }
function toggleMinimal() { document.body.classList.toggle('minimal'); bumpBar(); }
function toggleFs() { if (!document.fullscreenElement) document.documentElement.requestFullscreen?.().catch(()=>{}); else document.exitFullscreen?.().catch(()=>{}); bumpBar(); }
const qs = new URLSearchParams(location.search);
if (qs.get('transparent') === '1') document.body.classList.add('transparent');
if (qs.get('minimal') === '1') document.body.classList.add('minimal');
applySize();

let barTimer = null;
function bumpBar() {
  $('toolbar').classList.remove('hidden');
  clearTimeout(barTimer);
  barTimer = setTimeout(() => $('toolbar').classList.add('hidden'), 3500);
}
['mousemove','touchstart','keydown'].forEach(ev => window.addEventListener(ev, bumpBar, {passive:true}));
bumpBar();

function esc(s) { return String(s || '').replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c])); }

function renderHud(h) {
  const el = $('hudCard');
  if (!h || !h.visible) { el.className = 'hud-card'; el.innerHTML = ''; return false; }
  el.className = 'hud-card show' + (h.isAlert ? ' alert' : '');
  let html = '<div class="hud-head"><span>' + esc(h.headline) + '</span><span class="hud-sec">' + (h.remainSec ? h.remainSec + 's' : '') + '</span></div><div class="hud-div"></div>';
  if (h.location) html += '<div class="hud-row"><span>最后位置</span><span style="color:#fff;font-weight:600">' + esc(h.location) + '</span></div>';
  if (h.threatLabel) html += '<div><span class="hud-threat">' + esc(h.threatLabel) + '</span></div>';
  const cloth = h.clothing || [];
  if (h.suspectBody || cloth.length) {
    html += '<div class="hud-cols">';
    if (h.suspectBody) html += '<div class="hud-col"><div class="hud-col-title">' + esc(h.suspectTitle || '嫌犯') + '</div><div style="color:#cbd5e1">' + esc(h.suspectBody) + '</div></div>';
    if (cloth.length) html += '<div class="hud-col"><div class="hud-col-title">衣物特征</div><div class="hud-cloth">' + cloth.map(esc).join('<br/>') + '</div></div>';
    html += '</div>';
  }
  if (h.vehicle) html += '<div class="hud-row"><span>载具</span><span>' + esc(h.vehicle) + '</span></div>';
  if (h.destination) html += '<div class="hud-row"><span>部署点</span><span>' + esc(h.destination) + '</span></div>';
  if (h.units && h.units.length) html += '<div class="hud-row"><span>支援</span><span>' + esc(h.units.join(' / ')) + '</span></div>';
  if (h.bannerAlert) html += '<div class="hud-banner">▲ ' + esc(h.bannerAlert) + '</div>';
  el.innerHTML = html;
  return true;
}

function render(d) {
  const fg = d.color || '#ffffff';
  document.documentElement.style.setProperty('--fg', fg);
  $('badge').textContent = d.typeLabel || '';
  $('station').textContent = d.station || '';
  $('speaker').textContent = d.speaker || '';
  $('zh').textContent = d.zh || '';
  $('src').textContent = d.src || '';
  const hasStroke = d.stroke !== false;
  $('zh').classList.toggle('stroke', hasStroke);
  $('src').classList.toggle('stroke', hasStroke);

  const hasHud = renderHud(d.policeHud);
  const stBox = $('stationBox');
  if (d.logoUrl) {
    $('stationLogo').src = d.logoUrl;
    $('stationZh').textContent = d.station || '';
    $('stationEn').textContent = d.stationEn || '';
    stBox.className = 'station-box show';
  } else {
    stBox.className = 'station-box';
  }
  const leftCol = $('leftCol');
  leftCol.className = 'left-col' + (hasHud ? ' has-hud' : '') + ((!hasHud && !d.logoUrl) ? ' empty' : '');

  const pf = d.policeFeed || [];
  const pfEl = $('policeFeed');
  if (pf.length) {
    pfEl.className = 'police-feed show';
    pfEl.innerHTML = pf.map((line, i) => {
      if (i === 0) {
        return '<div class="pf-item latest"><div class="pf-tag">' + esc(line.speaker ? '警用 · ' + line.speaker : '警用无线电 · 最新') + '</div>'
          + (line.zh ? '<div class="pf-zh">' + esc(line.zh) + '</div>' : '')
          + (line.src ? '<div class="pf-src">' + esc(line.src) + '</div>' : '') + '</div>';
      }
      return '<div class="pf-item">' + esc(line.zh || line.src) + '</div>';
    }).join('');
  } else {
    pfEl.className = 'police-feed';
    pfEl.innerHTML = '';
  }

  const hasText = Boolean((d.zh && d.zh.trim()) || (d.src && d.src.trim()) || pf.length);
  $('idle').style.display = hasText ? 'none' : 'block';
  if (!hasText) $('idle').textContent = d.status || '正在监听游戏音频...';
}

function connectSse() {
  const es = new EventSource('/events');
  es.onopen = () => { $('dot').className = 'dot ok'; $('conn').textContent = '已同步'; };
  es.onmessage = ev => { try { render(JSON.parse(ev.data)); } catch (_) {} };
  es.onerror = () => { $('dot').className = 'dot err'; $('conn').textContent = '重连中...'; };
}
connectSse();
</script>
</body>
</html>"""

private const val UPLOAD_HTML = """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>GTA VI 字幕包拖拽热更新 & 排障工具</title>
<style>
  body {
    margin: 0; padding: 28px 20px; background: #0a0e17; color: #f8fafc;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
  }
  .container { max-width: 720px; margin: 0 auto; display: flex; flex-direction: column; gap: 20px; }
  .card {
    background: #121826; border: 1px solid rgba(255,255,255,0.12);
    border-radius: 16px; padding: 20px;
  }
  h1 { margin: 0 0 6px; font-size: 22px; }
  .sub { color: #94a3b8; font-size: 13px; margin: 0; }
  .dropzone {
    margin-top: 16px; border: 2px dashed rgba(56, 189, 248, 0.48);
    border-radius: 14px; padding: 36px 20px; text-align: center;
    background: rgba(56, 189, 248, 0.05); cursor: pointer; transition: .2s;
  }
  .dropzone.drag { border-color: #38bdf8; background: rgba(56, 189, 248, 0.14); }
  .bar-bg { height: 8px; border-radius: 99px; background: rgba(255,255,255,0.1); overflow: hidden; margin-top: 14px; display: none; }
  .bar-fg { height: 100%; width: 0%; background: linear-gradient(90deg, #38bdf8, #a78bfa); transition: width .12s; }
  .msg { margin-top: 12px; font-size: 13.5px; color: #7dd3fc; white-space: pre-wrap; }
  .msg.err { color: #f87171; }
  .msg.ok { color: #4ade80; }
  .cap-list { display: flex; flex-direction: column; gap: 8px; margin-top: 12px; }
  .cap-row {
    display: flex; justify-content: space-between; align-items: center;
    background: rgba(255,255,255,0.04); padding: 10px 14px; border-radius: 10px; font-size: 13px;
  }
  a.dl { color: #38bdf8; text-decoration: none; font-weight: 600; }
  a.back { color: #94a3b8; font-size: 13px; text-decoration: none; }
</style>
</head>
<body>
<div class="container">
  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:center;">
      <div>
        <h1>电脑浏览器拖拽热更新（免插数据线）</h1>
        <p class="sub">支持 increment-*.zip、base_packs.zip、police_pack*.zip 或 police-hud-pack.sqlite，传完自动重载生效。</p>
      </div>
      <a class="back" href="/">← 返回副屏</a>
    </div>
    <input type="file" id="fileInput" style="display:none" />
    <div class="dropzone" id="dropzone">
      <div style="font-size:16px;font-weight:600;">将更新包文件拖到这里，或点击选择文件</div>
      <div style="font-size:12px;color:#94a3b8;margin-top:6px;">文件通过局域网直传平板，无需数据线与重新安装 APK</div>
    </div>
    <div class="bar-bg" id="barBg"><div class="bar-fg" id="barFg"></div></div>
    <div class="msg" id="msg"></div>
  </div>

  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:center;">
      <div>
        <div style="font-size:16px;font-weight:700;">平板排障抓包下载（最近 10 秒 WAV + 诊断日志）</div>
        <p class="sub">在平板设置或调试面板点击「抓取最近 10 秒排障音频」后，刷新此处即可直接下载到电脑分析。</p>
      </div>
      <button onclick="loadCaptures()" style="border:0;background:#1e293b;color:#7dd3fc;padding:6px 12px;border-radius:8px;cursor:pointer;">刷新</button>
    </div>
    <div class="cap-list" id="capList"><div class="sub">加载中...</div></div>
  </div>
</div>
<script>
const dz = document.getElementById('dropzone');
const fi = document.getElementById('fileInput');
const barBg = document.getElementById('barBg');
const barFg = document.getElementById('barFg');
const msg = document.getElementById('msg');

dz.onclick = () => fi.click();
dz.ondragover = e => { e.preventDefault(); dz.classList.add('drag'); };
dz.ondragleave = () => dz.classList.remove('drag');
dz.ondrop = e => { e.preventDefault(); dz.classList.remove('drag'); if (e.dataTransfer.files.length) uploadFile(e.dataTransfer.files[0]); };
fi.onchange = () => { if (fi.files.length) uploadFile(fi.files[0]); fi.value = ''; };

function uploadFile(file) {
  barBg.style.display = 'block';
  barFg.style.width = '0%';
  msg.className = 'msg';
  msg.textContent = '正在上传 ' + file.name + ' (' + (file.size / 1048576).toFixed(2) + ' MB)...';
  const xhr = new XMLHttpRequest();
  xhr.open('POST', '/api/upload?filename=' + encodeURIComponent(file.name), true);
  xhr.upload.onprogress = e => {
    if (e.lengthComputable) {
      const pct = Math.round((e.loaded / e.total) * 100);
      barFg.style.width = pct + '%';
      msg.textContent = pct < 100 ? ('正在上传 ' + file.name + ' · ' + pct + '%') : '上传完毕，平板正在校验并原子写入资源库，请稍候...';
    }
  };
  xhr.onload = () => {
    try {
      const res = JSON.parse(xhr.responseText || '{}');
      if (res.ok) { msg.className = 'msg ok'; msg.textContent = '✅ ' + res.message; }
      else { msg.className = 'msg err'; msg.textContent = '❌ ' + (res.message || '更新失败'); }
    } catch (_) {
      msg.className = 'msg err'; msg.textContent = '❌ 响应解析失败 (HTTP ' + xhr.status + ')';
    }
  };
  xhr.onerror = () => { msg.className = 'msg err'; msg.textContent = '❌ 网络传输中断，请确认平板屏幕常亮且在同一 Wi-Fi 下'; };
  xhr.send(file);
}

async function loadCaptures() {
  const el = document.getElementById('capList');
  try {
    const r = await fetch('/api/captures');
    const data = await r.json();
    const files = data.files || [];
    if (!files.length) { el.innerHTML = '<div class="sub">暂无抓包文件</div>'; return; }
    el.innerHTML = files.map(f =>
      '<div class="cap-row"><span>' + f.name + ' (' + (f.size / 1024).toFixed(1) + ' KB)</span>'
      + '<a class="dl" href="' + f.url + '">下载</a></div>'
    ).join('');
  } catch (_) {
    el.innerHTML = '<div class="sub">获取抓包列表失败</div>';
  }
}
loadCaptures();
</script>
</body>
</html>"""
