package com.gtaviradio.subtitles

import android.Manifest
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gtaviradio.subtitles.audio.DebugDiagnostics
import com.gtaviradio.subtitles.audio.RecognitionController
import com.gtaviradio.subtitles.data.OfflineLibrarySearcher
import com.gtaviradio.subtitles.data.PackUpdater
import com.gtaviradio.subtitles.data.PolicePackImporter
import com.gtaviradio.subtitles.data.ResourcePackInfo
import com.gtaviradio.subtitles.data.ResourcePackManager
import com.gtaviradio.subtitles.data.SettingsRepository
import com.gtaviradio.subtitles.data.SubtitleSettings
import com.gtaviradio.subtitles.network.LanSubtitleSender
import com.gtaviradio.subtitles.network.LanWebSubtitleServer
import com.gtaviradio.subtitles.service.ListeningForegroundService
import com.gtaviradio.subtitles.ui.DebugPanelDialog
import com.gtaviradio.subtitles.ui.HistoryFavoritesSheet
import com.gtaviradio.subtitles.ui.LanSubtitleDialog
import com.gtaviradio.subtitles.ui.OfflineLibrarySearchDialog
import com.gtaviradio.subtitles.ui.PoliceImportState
import com.gtaviradio.subtitles.ui.SettingsSheet
import com.gtaviradio.subtitles.ui.SubtitleScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private lateinit var controller: RecognitionController
    private var isInPipModeState by mutableStateOf(false)
    @Volatile private var autoPipEnabled: Boolean = true
    @Volatile private var micGrantedForPip: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableImmersiveMode()

        DebugDiagnostics.installCrashHandler(filesDir)
        DebugDiagnostics.loadPriorCrashIfPresent(filesDir)

        controller = RecognitionController(applicationContext)
        val packManager = ResourcePackManager(applicationContext)
        val policeImporter = PolicePackImporter(applicationContext)
        val packUpdater = PackUpdater(applicationContext)
        val offlineSearcher = OfflineLibrarySearcher(applicationContext)
        val settingsRepo = SettingsRepository(applicationContext)
        val lanSender = LanSubtitleSender()
        val lanWebServer = LanWebSubtitleServer(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            val uiState by controller.uiState.collectAsState()
            val historyList by controller.historyStore.history.collectAsState()
            val favoriteSongs by controller.historyStore.favorites.collectAsState()
            val sessionStats by controller.historyStore.stats.collectAsState()

            LaunchedEffect(Unit) {
                controller.setChiakiCallbacks()
            }
            val loadedSettings by settingsRepo.settingsFlow.collectAsState(initial = null)
            val settings = loadedSettings ?: SubtitleSettings()
            var packs by remember { mutableStateOf<List<ResourcePackInfo>>(emptyList()) }
            var showSettings by remember { mutableStateOf(false) }
            var showDebugPanel by remember { mutableStateOf(false) }
            var showLanOutput by remember { mutableStateOf(false) }
            var showHistorySheet by remember { mutableStateOf(false) }
            var showOfflineSearch by remember { mutableStateOf(false) }
            var policeImportState by remember { mutableStateOf<PoliceImportState>(PoliceImportState.Idle) }
            var packUpdateStatus by remember { mutableStateOf("") }
            var packUpdateBusy by remember { mutableStateOf(false) }
            var isCalibratingNoise by remember { mutableStateOf(false) }

            var hasMicPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }

            LaunchedEffect(settings.enablePipMode, hasMicPermission) {
                autoPipEnabled = settings.enablePipMode
                micGrantedForPip = hasMicPermission
            }

            // 前台音频保活服务（鸿蒙 4.2 / Android 12 切后台或 PiP 保持麦克风/声卡不断线）
            LaunchedEffect(settings.enableBgService, hasMicPermission, uiState.isRunning) {
                if (settings.enableBgService && hasMicPermission && uiState.isRunning) {
                    ListeningForegroundService.start(applicationContext, "实时监听游戏音频（画中画/后台保活已开启）")
                } else {
                    ListeningForegroundService.stop(applicationContext)
                }
            }

            val reloadPacksAfterHotUpdate: suspend () -> Unit = {
                val latestPacks = withContext(Dispatchers.IO) {
                    controller.reloadHudStore()
                    packManager.listInstalledPacks()
                }
                packs = latestPacks
                val activeSettings = loadedSettings ?: settings
                val enabled = latestPacks.filter { p ->
                    when (p.id) {
                        "radio" -> activeSettings.enableRadio
                        "music" -> activeSettings.enableMusic
                        "npc" -> activeSettings.enableNpc
                        "police" -> activeSettings.enablePolice
                        else -> false
                    }
                }
                withContext(Dispatchers.IO) {
                    controller.loadPacks(enabled, force = true)
                }
                if (hasMicPermission && enabled.isNotEmpty()) {
                    controller.start()
                }
            }

            val startNoiseCalibration: () -> Unit = {
                if (!isCalibratingNoise) {
                    scope.launch {
                        isCalibratingNoise = true
                        Toast.makeText(this@MainActivity, "请保持游戏静音，正在采样底噪 3 秒…", Toast.LENGTH_SHORT).show()
                        val samples = ArrayList<Float>(30)
                        repeat(30) {
                            val db = controller.sampleCurrentLevelDb()
                            if (db > -99f) samples.add(db)
                            delay(100L)
                        }
                        isCalibratingNoise = false
                        if (samples.isEmpty()) {
                            Toast.makeText(this@MainActivity, "未采集到有效底噪电平", Toast.LENGTH_SHORT).show()
                        } else {
                            samples.sort()
                            val p75 = samples[(samples.size * 3 / 4).coerceAtMost(samples.lastIndex)]
                            val target = (p75 + 6f).roundToInt().toFloat().coerceIn(-82f, -38f)
                            settingsRepo.update { it.copy(silenceDb = target) }
                            Toast.makeText(
                                this@MainActivity,
                                "底噪约 ${p75.roundToInt()} dBFS，已自动设定静音门限为 ${target.roundToInt()} dBFS",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }

            val dumpAudioClipNow: () -> Unit = {
                scope.launch {
                    val res = withContext(Dispatchers.IO) { controller.dumpRecentAudioClip() }
                    if (res.isSuccess) {
                        val f = res.getOrNull()
                        Toast.makeText(
                            this@MainActivity,
                            "已保存 10 秒排障音频：${f?.name}（可在局域网 /upload 页面下载）",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            "抓包失败：${res.exceptionOrNull()?.message ?: "未知错误"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            val hotUpdatePickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        packUpdateBusy = true
                        packUpdateStatus = "准备读取更新文件…"
                        val res = packUpdater.importUpdate(uri) { msg ->
                            packUpdateStatus = msg
                        }
                        if (res.isSuccess) {
                            packUpdateStatus = res.getOrDefault("更新完成")
                            reloadPacksAfterHotUpdate()
                        } else {
                            packUpdateStatus = "热更新失败：${res.exceptionOrNull()?.message ?: "未知错误"}"
                        }
                        packUpdateBusy = false
                    }
                }
            }

            val zipPickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        val res = policeImporter.importFromZip(uri) { progress ->
                            policeImportState = PoliceImportState.Importing(progress)
                        }
                        if (res.isSuccess) {
                            packs = withContext(Dispatchers.IO) { packManager.listInstalledPacks() }
                            settingsRepo.update { it.copy(enablePolice = true) }
                            policeImportState = PoliceImportState.Idle
                        } else {
                            policeImportState = PoliceImportState.Error(
                                res.exceptionOrNull()?.message ?: "导入失败"
                            )
                        }
                    }
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasMicPermission = granted
            }

            LaunchedEffect(loadedSettings) {
                loadedSettings?.let { controller.updateSettings(it) }
            }

            LaunchedEffect(settings.lanSubtitleAddress, settings.languageMode, showLanOutput) {
                val destination = LanSubtitleSender.parseAddress(settings.lanSubtitleAddress.orEmpty())
                if (destination == null || showLanOutput) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    lanSender.forward(destination, settings.languageMode, controller.uiState)
                }
            }

            val webServerState by lanWebServer.state.collectAsState()
            LaunchedEffect(settings.lanWebServerEnabled) {
                if (settings.lanWebServerEnabled) {
                    lanWebServer.start(
                        scope = scope,
                        uiStates = controller.uiState,
                        settingsFlow = settingsRepo.settingsFlow,
                        onHotUpdateUploaded = { file, fileName ->
                            val res = packUpdater.importUpdateFromFile(file, fileName) { msg ->
                                packUpdateStatus = msg
                            }
                            if (res.isSuccess) {
                                packUpdateStatus = res.getOrDefault("局域网热更新完成")
                                reloadPacksAfterHotUpdate()
                            }
                            res
                        }
                    )
                } else {
                    lanWebServer.stop()
                }
            }

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    packManager.ensureAllDefaultPacksExtracted()
                    packs = packManager.listInstalledPacks()
                }
                if (!hasMicPermission) {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            LaunchedEffect(
                packs,
                loadedSettings?.enableRadio,
                loadedSettings?.enableMusic,
                loadedSettings?.enableNpc,
                loadedSettings?.enablePolice
            ) {
                val activeSettings = loadedSettings ?: return@LaunchedEffect
                if (packs.isEmpty()) return@LaunchedEffect
                val enabled = packs.filter { p ->
                    when (p.id) {
                        "radio" -> activeSettings.enableRadio
                        "music" -> activeSettings.enableMusic
                        "npc" -> activeSettings.enableNpc
                        "police" -> activeSettings.enablePolice
                        else -> false
                    }
                }
                withContext(Dispatchers.IO) {
                    controller.loadPacks(enabled)
                }
                controller.updateSettings(activeSettings)
                if (hasMicPermission && enabled.isNotEmpty()) {
                    controller.start()
                }
            }

            LaunchedEffect(hasMicPermission, uiState.packName) {
                if (hasMicPermission && uiState.packName.isNotEmpty() && !uiState.isRunning) {
                    controller.start()
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    ListeningForegroundService.stop(applicationContext)
                    lanWebServer.stop()
                    controller.release()
                }
            }

            val isCurrentFav = remember(favoriteSongs, uiState.trackTitle, uiState.stationZh) {
                controller.historyStore.isFavoriteSong(uiState.trackTitle, uiState.stationZh)
            }

            SubtitleScreen(
                uiState = uiState,
                settings = settings,
                hasMicPermission = hasMicPermission,
                isInPipMode = isInPipModeState,
                isCurrentSongFavorite = isCurrentFav,
                isCalibratingNoise = isCalibratingNoise,
                onRequestMicPermission = {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onOpenSettings = { showSettings = true },
                onOpenHistory = { showHistorySheet = true },
                onClearPoliceHud = {
                    controller.clearPoliceHudAndFeed()
                    Toast.makeText(this@MainActivity, "已消星清空警情卡与滚屏", Toast.LENGTH_SHORT).show()
                },
                onToggleFavoriteSong = {
                    val saved = controller.historyStore.toggleFavoriteSong(
                        trackTitle = uiState.trackTitle,
                        stationZh = uiState.stationZh,
                        stationEn = uiState.stationEn,
                        sampleLine = uiState.zhText.ifBlank { uiState.srcText }
                    )
                    Toast.makeText(
                        this@MainActivity,
                        if (saved) "已收藏到电台歌单" else "已移出收藏歌单",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onEnterPip = { enterMiniPipMode() },
                onCalibrateNoiseFloor = { startNoiseCalibration() },
                onQuickUpdate = { transform ->
                    scope.launch { settingsRepo.update(transform) }
                }
            )

            if (showSettings && !isInPipModeState) {
                SettingsSheet(
                    settings = settings,
                    uiState = uiState,
                    packs = packs,
                    policeImportState = policeImportState,
                    packUpdateStatus = packUpdateStatus,
                    packUpdateBusy = packUpdateBusy,
                    isCalibratingNoise = isCalibratingNoise,
                    onImportPoliceZip = {
                        zipPickerLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onRemovePolicePack = {
                        scope.launch {
                            settingsRepo.update { it.copy(enablePolice = false) }
                            policeImporter.remove()
                            packs = withContext(Dispatchers.IO) { packManager.listInstalledPacks() }
                        }
                    },
                    onImportHotUpdate = {
                        hotUpdatePickerLauncher.launch(arrayOf("*/*"))
                    },
                    onOpenDebugPanel = {
                        showSettings = false
                        showDebugPanel = true
                    },
                    onOpenLanOutput = {
                        showSettings = false
                        showLanOutput = true
                    },
                    onOpenHistory = {
                        showSettings = false
                        showHistorySheet = true
                    },
                    onOpenOfflineSearch = {
                        showSettings = false
                        showOfflineSearch = true
                    },
                    onCalibrateNoiseFloor = { startNoiseCalibration() },
                    onDumpAudioClip = { dumpAudioClipNow() },
                    onUpdate = { transform ->
                        scope.launch { settingsRepo.update(transform) }
                    },
                    onDismiss = { showSettings = false }
                )
            }

            if (showHistorySheet && !isInPipModeState) {
                HistoryFavoritesSheet(
                    history = historyList,
                    favorites = favoriteSongs,
                    stats = sessionStats,
                    onClearHistory = { controller.historyStore.clearHistory() },
                    onToggleFavoriteFromHistory = { rec ->
                        controller.historyStore.toggleFavoriteSong(
                            trackTitle = rec.trackTitle,
                            stationZh = rec.stationTitle,
                            stationEn = "",
                            sampleLine = rec.zhText.ifBlank { rec.srcText }
                        )
                    },
                    onRemoveFavorite = { key -> controller.historyStore.removeFavorite(key) },
                    onExportFavoritesText = { controller.historyStore.exportFavoritesText() },
                    onOpenOfflineSearch = {
                        showHistorySheet = false
                        showOfflineSearch = true
                    },
                    onDismiss = { showHistorySheet = false }
                )
            }

            if (showOfflineSearch && !isInPipModeState) {
                OfflineLibrarySearchDialog(
                    searcher = offlineSearcher,
                    onDismiss = { showOfflineSearch = false }
                )
            }

            if (showDebugPanel && !isInPipModeState) {
                DebugPanelDialog(
                    onResetProbeCache = { controller.resetAudioProbeCache() },
                    onDumpAudioClip = { dumpAudioClipNow() },
                    onDismiss = { showDebugPanel = false }
                )
            }

            if (showLanOutput && !isInPipModeState) {
                LanSubtitleDialog(
                    initialAddress = settings.lanSubtitleAddress,
                    webServerEnabled = settings.lanWebServerEnabled,
                    webServerState = webServerState,
                    onToggleWebServer = { enabled ->
                        scope.launch { settingsRepo.update { it.copy(lanWebServerEnabled = enabled) } }
                    },
                    sendTest = lanSender::sendTest,
                    onSave = { address ->
                        scope.launch {
                            settingsRepo.update { it.copy(lanSubtitleAddress = address) }
                            showLanOutput = false
                        }
                    },
                    onDismiss = { showLanOutput = false }
                )
            }
        }
    }

    private fun enterMiniPipMode() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (autoPipEnabled && micGrantedForPip && !isInPictureInPictureMode) {
            enterMiniPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            enableImmersiveMode()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::controller.isInitialized) {
            controller.onForegroundResumed()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isInPipModeState) enableImmersiveMode()
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
