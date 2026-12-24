package com.gtaviradio.subtitles

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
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
import com.gtaviradio.subtitles.data.PackUpdater
import com.gtaviradio.subtitles.data.PolicePackImporter
import com.gtaviradio.subtitles.data.ResourcePackInfo
import com.gtaviradio.subtitles.data.ResourcePackManager
import com.gtaviradio.subtitles.data.SettingsRepository
import com.gtaviradio.subtitles.data.SubtitleSettings
import com.gtaviradio.subtitles.network.LanSubtitleSender
import com.gtaviradio.subtitles.network.LanWebSubtitleServer
import com.gtaviradio.subtitles.ui.DebugPanelDialog
import com.gtaviradio.subtitles.ui.LanSubtitleDialog
import com.gtaviradio.subtitles.ui.PoliceImportState
import com.gtaviradio.subtitles.ui.SettingsSheet
import com.gtaviradio.subtitles.ui.SubtitleScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var controller: RecognitionController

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
        val settingsRepo = SettingsRepository(applicationContext)
        val lanSender = LanSubtitleSender()
        val lanWebServer = LanWebSubtitleServer()

        setContent {
            val scope = rememberCoroutineScope()
            val uiState by controller.uiState.collectAsState()
            val streamingState by controller.streamingState.collectAsState()
            LaunchedEffect(Unit) {
                controller.setChiakiCallbacks()
            }
            val loadedSettings by settingsRepo.settingsFlow.collectAsState(initial = null)
            val settings = loadedSettings ?: SubtitleSettings()
            var packs by remember { mutableStateOf<List<ResourcePackInfo>>(emptyList()) }
            var showSettings by remember { mutableStateOf(false) }
            var showDebugPanel by remember { mutableStateOf(false) }
            var showLanOutput by remember { mutableStateOf(false) }
            var policeImportState by remember { mutableStateOf<PoliceImportState>(PoliceImportState.Idle) }
            var packUpdateStatus by remember { mutableStateOf("") }
            var packUpdateBusy by remember { mutableStateOf(false) }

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

            var hasMicPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                )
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
                    lanWebServer.start(scope, controller.uiState, settingsRepo.settingsFlow)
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
                    lanWebServer.stop()
                    controller.release()
                }
            }

            SubtitleScreen(
                uiState = uiState,
                settings = settings,
                hasMicPermission = hasMicPermission,
                onRequestMicPermission = {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onOpenSettings = { showSettings = true },
                onQuickUpdate = { transform ->
                    scope.launch { settingsRepo.update(transform) }
                }
            )

            if (showSettings) {
                SettingsSheet(
                    settings = settings,
                    uiState = uiState,
                    packs = packs,
                    policeImportState = policeImportState,
                    packUpdateStatus = packUpdateStatus,
                    packUpdateBusy = packUpdateBusy,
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
                    onUpdate = { transform ->
                        scope.launch { settingsRepo.update(transform) }
                    },
                    onDismiss = { showSettings = false }
                )
            }

            if (showDebugPanel) {
                DebugPanelDialog(
                    onResetProbeCache = { controller.resetAudioProbeCache() },
                    onDismiss = { showDebugPanel = false }
                )
            }

            if (showLanOutput) {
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

    override fun onResume() {
        super.onResume()
        if (::controller.isInitialized) {
            controller.onForegroundResumed()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveMode()
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
