package com.gtaviradio.subtitles.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gtaviradio.subtitles.audio.EngineState
import com.gtaviradio.subtitles.audio.SubtitleUiState
import com.gtaviradio.subtitles.data.LanguageMode
import com.gtaviradio.subtitles.data.StationMediaCatalog
import com.gtaviradio.subtitles.data.StationVisualInfo
import com.gtaviradio.subtitles.data.SubtitleCue
import com.gtaviradio.subtitles.data.SubtitleSettings
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SubtitleScreen(
    uiState: SubtitleUiState,
    settings: SubtitleSettings,
    hasMicPermission: Boolean,
    isInPipMode: Boolean = false,
    isCurrentSongFavorite: Boolean = false,
    isCalibratingNoise: Boolean = false,
    onRequestMicPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onClearPoliceHud: () -> Unit = {},
    onToggleFavoriteSong: () -> Unit = {},
    onEnterPip: () -> Unit = {},
    onCalibrateNoiseFloor: () -> Unit = {},
    onQuickUpdate: ((SubtitleSettings) -> SubtitleSettings) -> Unit
) {
    // 原生画中画模式：极简高对比迷你小窗
    if (isInPipMode) {
        PipMiniSubtitleView(uiState = uiState, settings = settings)
        return
    }

    val context = LocalContext.current

    // 暂停/冻结字幕快照：锁住当前画面防刷走，恢复后立刻追上实时进度
    var isFrozen by remember { mutableStateOf(false) }
    var frozenSnapshot by remember { mutableStateOf(uiState) }
    val displayState = if (isFrozen) frozenSnapshot else uiState

    // 悬浮迷你调音条 & 夜间压暗滑条（互斥弹出，不遮挡字幕）
    var activeQuickOverlay by remember { mutableIntStateOf(0) } // 0=无 1=迷你调音 2=夜间压暗

    // 底部快捷栏：无操作 3.5 秒自动隐藏（浮条展开时不自动藏起）
    var dockVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(interactionTick, activeQuickOverlay) {
        dockVisible = true
        if (activeQuickOverlay == 0) {
            delay(3500L)
            dockVisible = false
        }
    }

    // 防烧屏微幅像素漂移（每 60 秒平滑微移 ±4dp）
    var burnInStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(settings.burnInProtection) {
        if (settings.burnInProtection) {
            while (true) {
                delay(60_000L)
                burnInStep = (burnInStep + 1) % 8
            }
        } else {
            burnInStep = 0
        }
    }
    val driftPatternX = remember { listOf(0f, 3f, 4f, 2f, 0f, -3f, -4f, -2f) }
    val driftPatternY = remember { listOf(0f, -2f, 1f, 3f, 2f, 1f, -2f, -3f) }
    val burnInOffsetX by animateDpAsState(
        targetValue = if (settings.burnInProtection) driftPatternX[burnInStep].dp else 0.dp,
        animationSpec = tween(1200),
        label = "burnInX"
    )
    val burnInOffsetY by animateDpAsState(
        targetValue = if (settings.burnInProtection) driftPatternY[burnInStep].dp else 0.dp,
        animationSpec = tween(1200),
        label = "burnInY"
    )

    val showPoliceFeed = settings.policeMinHoldSec > 0.1f && displayState.policeFeed.isNotEmpty()
    val showMainList = displayState.cues.isNotEmpty() && !(showPoliceFeed && displayState.packId == "police")
    val hasPoliceHud = settings.showPoliceHudCard && displayState.policeHud != null && displayState.policeHud.hasContent

    // 当前活跃的视觉台标/警徽信息
    val effectivePackId = when {
        showMainList -> displayState.packId
        showPoliceFeed || hasPoliceHud -> "police"
        else -> displayState.packId
    }
    val stationVisual = remember(
        effectivePackId,
        displayState.stationEn,
        displayState.stationZh,
        displayState.trackTitle,
        displayState.policeAgency
    ) {
        if (effectivePackId.isEmpty()) null
        else StationMediaCatalog.resolveStationVisual(
            context = context,
            packId = effectivePackId,
            stationEn = displayState.stationEn,
            stationZh = displayState.stationZh,
            trackTitle = displayState.trackTitle,
            policeAgency = displayState.policeAgency
        )
    }

    val targetTopBg = when {
        settings.pureBlackMode -> Color.Black
        stationVisual != null -> stationVisual.glowTop
        else -> Color(0xFF0A0D1A)
    }
    val targetBottomBg = when {
        settings.pureBlackMode -> Color.Black
        stationVisual != null -> stationVisual.glowBottom
        else -> Color(0xFF14091B)
    }
    val animTopBg by animateColorAsState(targetValue = targetTopBg, animationSpec = tween(700), label = "bgTop")
    val animBottomBg by animateColorAsState(targetValue = targetBottomBg, animationSpec = tween(700), label = "bgBottom")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (settings.pureBlackMode) {
                    Brush.verticalGradient(listOf(Color.Black, Color.Black))
                } else {
                    Brush.linearGradient(
                        colors = listOf(animTopBg, Color(0xFF05070C), animBottomBg)
                    )
                }
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            interactionTick++
                        }
                    }
                }
            }
    ) {
        val isWideScreen = maxWidth >= 700.dp
        val screenHeight = maxHeight
        val listState = rememberLazyListState()
        var userTouchedScroll by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }

        LaunchedEffect(listState.interactionSource) {
            listState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> {
                        isDragging = true
                        userTouchedScroll = true
                    }
                    is DragInteraction.Stop, is DragInteraction.Cancel -> {
                        isDragging = false
                    }
                }
            }
        }

        LaunchedEffect(isDragging, listState.isScrollInProgress, isFrozen) {
            if (!isFrozen && !isDragging && !listState.isScrollInProgress && userTouchedScroll) {
                delay(1000L)
                userTouchedScroll = false
                val target = displayState.activeCueIndex.coerceAtLeast(0)
                if (target < displayState.cues.size) {
                    listState.animateScrollToItem(target)
                }
            }
        }

        LaunchedEffect(displayState.trackN, displayState.activeCueIndex, isFrozen) {
            if (!isFrozen && !userTouchedScroll && displayState.cues.isNotEmpty()) {
                val target = displayState.activeCueIndex.coerceAtLeast(0)
                if (target < displayState.cues.size) {
                    listState.animateScrollToItem(target)
                }
            }
        }

        // 主内容层（带防烧屏微移）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = burnInOffsetX, y = burnInOffsetY)
        ) {
            if (!hasMicPermission) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = Color(0xFFFF4D8D),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("需要音频输入权限以接收外接声卡或麦克风信号", color = Color.White, fontSize = 18.sp)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onRequestMicPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF4D8D))
                    ) {
                        Text("授予音频权限", color = Color.White)
                    }
                }
            } else if (isWideScreen) {
                // ================= 横屏平板主布局（左图/警情卡 + 右双语大字幕/3条警用滚屏） =================
                val hudOnLeft = settings.hudPositionLeft
                val showLeftPanel = !settings.pureBlackMode && (stationVisual != null || (hudOnLeft && hasPoliceHud))

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    if (showLeftPanel || (hudOnLeft && hasPoliceHud)) {
                        Column(
                            modifier = Modifier
                                .width(340.dp)
                                .fillMaxHeight(),
                            verticalArrangement = if (hudOnLeft && hasPoliceHud) Arrangement.Top else Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (hudOnLeft && hasPoliceHud) {
                                PoliceHudCard(
                                    snapshot = displayState.policeHud,
                                    visible = true,
                                    onClearHud = onClearPoliceHud,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (!settings.pureBlackMode && stationVisual != null) {
                                val canFav = (effectivePackId == "music" || effectivePackId == "radio") &&
                                    (displayState.trackTitle.isNotBlank() || displayState.stationZh.isNotBlank() || displayState.stationEn.isNotBlank())
                                Box(
                                    modifier = if (hudOnLeft && hasPoliceHud) {
                                        Modifier.weight(1f).fillMaxWidth()
                                    } else {
                                        Modifier.fillMaxWidth()
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    StationBadgePanel(
                                        visual = stationVisual,
                                        packId = effectivePackId,
                                        compact = hudOnLeft && hasPoliceHud,
                                        canFavorite = canFav,
                                        isFavorite = isCurrentSongFavorite,
                                        onToggleFavorite = onToggleFavoriteSong
                                    )
                                }
                            }
                        }
                    }

                    // 主内容区
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        when {
                            showMainList && showPoliceFeed -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PoliceFeedOverlay(
                                        lines = displayState.policeFeed,
                                        settings = settings,
                                        compactMode = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        MainSubtitleList(
                                            listState = listState,
                                            uiState = displayState,
                                            settings = settings,
                                            verticalPadding = screenHeight * 0.22f
                                        )
                                    }
                                }
                            }
                            showMainList -> {
                                MainSubtitleList(
                                    listState = listState,
                                    uiState = displayState,
                                    settings = settings,
                                    verticalPadding = screenHeight * 0.36f
                                )
                            }
                            showPoliceFeed -> {
                                PoliceFeedOverlay(
                                    lines = displayState.policeFeed,
                                    settings = settings,
                                    compactMode = false,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .fillMaxWidth()
                                )
                            }
                            else -> {
                                IdleSplashPanel(
                                    uiState = displayState,
                                    settings = settings,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                    }

                    if (!hudOnLeft && hasPoliceHud) {
                        Column(
                            modifier = Modifier
                                .width(340.dp)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.Top,
                            horizontalAlignment = Alignment.End
                        ) {
                            PoliceHudCard(
                                snapshot = displayState.policeHud,
                                visible = true,
                                onClearHud = onClearPoliceHud,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                // ================= 竖屏/小屏兼容布局 =================
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (hasPoliceHud) {
                        PoliceHudCard(
                            snapshot = displayState.policeHud,
                            visible = true,
                            onClearHud = onClearPoliceHud,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            showMainList && showPoliceFeed -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    PoliceFeedOverlay(
                                        lines = displayState.policeFeed,
                                        settings = settings,
                                        compactMode = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        MainSubtitleList(
                                            listState = listState,
                                            uiState = displayState,
                                            settings = settings,
                                            verticalPadding = screenHeight * 0.20f
                                        )
                                    }
                                }
                            }
                            showMainList -> {
                                MainSubtitleList(
                                    listState = listState,
                                    uiState = displayState,
                                    settings = settings,
                                    verticalPadding = screenHeight * 0.34f
                                )
                            }
                            showPoliceFeed -> {
                                PoliceFeedOverlay(
                                    lines = displayState.policeFeed,
                                    settings = settings,
                                    compactMode = false,
                                    modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                                )
                            }
                            else -> {
                                IdleSplashPanel(
                                    uiState = displayState,
                                    settings = settings,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ================= 应用内夜间防眩光压暗滤镜（覆盖主内容，不遮暗底部控制栏） =================
        if (settings.nightDimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = settings.nightDimAlpha.coerceIn(0f, 0.72f)))
            )
        }

        // 冻结提示角标（点击立刻恢复实时字幕）
        AnimatedVisibility(
            visible = isFrozen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 22.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xE0F59E0B))
                    .clickable { isFrozen = false }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Outlined.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                Text("字幕已冻结 · 点击恢复实时", color = Color.Black, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // ================= 底部控制区：可选悬浮迷你调音/调暗条 + 快捷 Dock =================
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 悬浮迷你调音条（不遮挡字幕直接调 dB 衰减 & 底噪校准）
            AnimatedVisibility(
                visible = activeQuickOverlay == 1,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
            ) {
                FloatingAudioTunerBar(
                    uiState = uiState,
                    settings = settings,
                    isCalibrating = isCalibratingNoise,
                    onUpdate = { transform ->
                        interactionTick++
                        onQuickUpdate(transform)
                    },
                    onCalibrate = {
                        interactionTick++
                        onCalibrateNoiseFloor()
                    },
                    onClose = { activeQuickOverlay = 0 }
                )
            }

            // 悬浮夜间压暗条
            AnimatedVisibility(
                visible = activeQuickOverlay == 2,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
            ) {
                FloatingNightDimBar(
                    dimAlpha = settings.nightDimAlpha,
                    onChange = { v ->
                        interactionTick++
                        onQuickUpdate { it.copy(nightDimAlpha = v) }
                    },
                    onClose = { activeQuickOverlay = 0 }
                )
            }

            AnimatedVisibility(
                visible = dockVisible || !hasMicPermission || activeQuickOverlay != 0,
                enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 2 },
                exit = fadeOut(tween(420)) + slideOutVertically(tween(320)) { it / 2 }
            ) {
                BottomQuickDock(
                    uiState = uiState,
                    settings = settings,
                    isFrozen = isFrozen,
                    tunerOpen = activeQuickOverlay == 1,
                    dimOpen = activeQuickOverlay == 2,
                    onToggleTuner = {
                        interactionTick++
                        activeQuickOverlay = if (activeQuickOverlay == 1) 0 else 1
                    },
                    onToggleDim = {
                        interactionTick++
                        activeQuickOverlay = if (activeQuickOverlay == 2) 0 else 2
                    },
                    onToggleFreeze = {
                        interactionTick++
                        if (!isFrozen) {
                            frozenSnapshot = uiState
                            isFrozen = true
                        } else {
                            isFrozen = false
                        }
                    },
                    onOpenHistory = {
                        interactionTick++
                        activeQuickOverlay = 0
                        onOpenHistory()
                    },
                    onEnterPip = {
                        activeQuickOverlay = 0
                        onEnterPip()
                    },
                    onInteract = { interactionTick++ },
                    onQuickUpdate = { transform ->
                        interactionTick++
                        onQuickUpdate(transform)
                    },
                    onOpenSettings = {
                        interactionTick++
                        activeQuickOverlay = 0
                        onOpenSettings()
                    }
                )
            }
        }
    }
}

/**
 * 原生画中画（PiP）迷你字幕小窗布局：在平板切出去查攻略/看地图时保持高对比可读。
 */
@Composable
private fun PipMiniSubtitleView(
    uiState: SubtitleUiState,
    settings: SubtitleSettings
) {
    val latestPolice = uiState.policeFeed.firstOrNull()
    val usePolice = uiState.zhText.isBlank() && uiState.srcText.isBlank() && latestPolice != null
    val zh = if (usePolice) latestPolice?.zhText.orEmpty() else uiState.zhText
    val src = if (usePolice) latestPolice?.srcText.orEmpty() else uiState.srcText
    val packId = if (usePolice) "police" else uiState.packId
    val color = resolvePackColor(packId, settings)
    val showZh = settings.languageMode != LanguageMode.EN_ONLY
    val showEn = settings.languageMode != LanguageMode.ZH_ONLY
    val alertText = uiState.policeHud?.bannerAlert?.ifBlank { uiState.policeHud.threatLabel }.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060911))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (uiState.engineState == EngineState.LOCKED) Color(0xFF34D399) else Color(0xFF60A5FA))
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = uiState.stationZh.ifBlank { uiState.statusMessage.ifBlank { "GTA6 实时字幕" } },
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (zh.isBlank() && src.isBlank()) {
                Text(
                    text = "监听游戏音频中…",
                    color = Color.White.copy(alpha = 0.42f),
                    fontSize = 12.sp
                )
            } else {
                if (showZh && zh.isNotBlank()) {
                    Text(
                        text = zh,
                        color = color,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                }
                if (showEn && src.isNotBlank()) {
                    if (showZh && zh.isNotBlank()) Spacer(Modifier.height(2.dp))
                    Text(
                        text = src,
                        color = color.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        lineHeight = 14.sp
                    )
                }
            }
        }

        if (alertText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xC89B1C24))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "▲ $alertText",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FloatingAudioTunerBar(
    uiState: SubtitleUiState,
    settings: SubtitleSettings,
    isCalibrating: Boolean,
    onUpdate: ((SubtitleSettings) -> SubtitleSettings) -> Unit,
    onCalibrate: () -> Unit,
    onClose: () -> Unit
) {
    val normLevel = ((uiState.levelDb + 75f) / 75f).coerceIn(0f, 1f)
    val levelColor = when {
        uiState.isClipping || uiState.levelDb > -3.0f -> Color(0xFFEF4444)
        uiState.levelDb >= -32.0f -> Color(0xFF34D399)
        else -> Color(0xFFFBBF24)
    }

    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth(0.92f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xEB101622))
            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Tune, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                Text("实时悬浮调音", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "${String.format("%.1f", uiState.levelDb)} dBFS",
                    color = levelColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (uiState.isClipping) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFDC2626))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text("削顶 CLIP", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (settings.autoLevelLimiter && uiState.autoLimiterDb < -0.5f) {
                    Text(
                        text = "自动压限 ${String.format("%.1f", uiState.autoLimiterDb)} dB",
                        color = Color(0xFF7DD3FC),
                        fontSize = 11.5.sp
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCalibrate,
                    enabled = !isCalibrating,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (isCalibrating) "采样底噪中…" else "3秒底噪校准",
                        color = Color(0xFF7DD3FC),
                        fontSize = 11.5.sp
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "关闭调音条",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp).clickable(onClick = onClose)
                )
            }
        }

        // 宽实时电平条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(normLevel)
                    .height(6.dp)
                    .background(levelColor)
            )
        }

        // 输入衰减滑块（边看电平边滑）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "衰减 ${settings.inputAttenuationDb.roundToInt()} dB",
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 12.sp,
                modifier = Modifier.width(74.dp)
            )
            Slider(
                value = settings.inputAttenuationDb,
                onValueChange = { v -> onUpdate { it.copy(inputAttenuationDb = v.roundToInt().toFloat()) } },
                valueRange = -48f..0f,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF38BDF8),
                    activeTrackColor = Color(0xFF38BDF8),
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                ),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "门限 ${settings.silenceDb.roundToInt()}dB",
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
private fun FloatingNightDimBar(
    dimAlpha: Float,
    onChange: (Float) -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth(0.86f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xEB101622))
            .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Outlined.Brightness6, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
        Text(
            text = "夜间压暗 ${(dimAlpha * 100).roundToInt()}%",
            color = Color.White,
            fontSize = 12.5.sp,
            modifier = Modifier.width(86.dp)
        )
        Slider(
            value = dimAlpha,
            onValueChange = onChange,
            valueRange = 0f..0.70f,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFFBBF24),
                activeTrackColor = Color(0xFFFBBF24),
                inactiveTrackColor = Color.White.copy(alpha = 0.18f)
            ),
            modifier = Modifier.weight(1f)
        )
        if (dimAlpha > 0.01f) {
            Text(
                text = "还原",
                color = Color(0xFF7DD3FC),
                fontSize = 12.sp,
                modifier = Modifier.clickable { onChange(0f) }
            )
        }
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = "关闭",
            tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp).clickable(onClick = onClose)
        )
    }
}

@Composable
private fun MainSubtitleList(
    listState: androidx.compose.foundation.lazy.LazyListState,
    uiState: SubtitleUiState,
    settings: SubtitleSettings,
    verticalPadding: androidx.compose.ui.unit.Dp
) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = (settings.horizontalMarginDp * 0.5f).coerceIn(8f, 64f).dp),
        contentPadding = PaddingValues(vertical = verticalPadding),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        itemsIndexed(
            items = uiState.cues,
            key = { idx, cue -> "${uiState.libIndex}_${uiState.trackN}_${idx}_${cue.startSec}" }
        ) { index, cue ->
            val distance = if (uiState.activeCueIndex >= 0) abs(index - uiState.activeCueIndex) else index + 1
            val isActive = index == uiState.activeCueIndex
            LyricCueItem(
                cue = cue,
                isActive = isActive,
                distance = distance,
                packId = uiState.packId,
                settings = settings
            )
        }
    }
}

@Composable
private fun StationBadgePanel(
    visual: StationVisualInfo,
    packId: String,
    compact: Boolean,
    canFavorite: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {}
) {
    val context = LocalContext.current
    val bmp = remember(visual.logoAsset) {
        visual.logoAsset?.let { StationMediaCatalog.loadLogoBitmap(context, it) }
    }
    val logoSize = if (compact) 118.dp else 188.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        if (bmp != null) {
            val shape = if (visual.isSquareArtwork) RoundedCornerShape(22.dp) else RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .size(logoSize)
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.04f))
                    .padding(if (visual.isSquareArtwork) 0.dp else 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bmp,
                    contentDescription = visual.titleZh,
                    contentScale = if (visual.isSquareArtwork) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            val fallbackIcon = when (packId) {
                "music" -> Icons.Outlined.MusicNote
                "npc" -> Icons.Outlined.Forum
                else -> Icons.Outlined.Radio
            }
            val fallbackTint = when (packId) {
                "music" -> Color(0xFFFFE082)
                "npc" -> Color(0xFF80F2C2)
                else -> Color(0xFF7DD3FC)
            }
            Box(
                modifier = Modifier
                    .size(logoSize)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                fallbackTint.copy(alpha = 0.16f),
                                Color.White.copy(alpha = 0.04f)
                            )
                        )
                    )
                    .border(1.dp, fallbackTint.copy(alpha = 0.28f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = visual.titleZh,
                    tint = fallbackTint.copy(alpha = 0.88f),
                    modifier = Modifier.size(if (compact) 52.dp else 78.dp)
                )
            }
        }
        Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
        Text(
            text = visual.titleZh,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = if (compact) 16.sp else 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (visual.titleEn.isNotBlank() && visual.titleEn != visual.titleZh) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = visual.titleEn,
                color = Color.White.copy(alpha = 0.56f),
                fontSize = if (compact) 12.sp else 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        if (canFavorite) {
            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isFavorite) Color(0x33FF4D8D) else Color.White.copy(alpha = 0.08f))
                    .border(
                        1.dp,
                        if (isFavorite) Color(0xAAFF4D8D) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(999.dp)
                    )
                    .clickable(onClick = onToggleFavorite)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "收藏歌曲",
                    tint = if (isFavorite) Color(0xFFFF6BA3) else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isFavorite) "已收入歌单" else "收藏本曲",
                    color = if (isFavorite) Color(0xFFFFB8D2) else Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun IdleSplashPanel(
    uiState: SubtitleUiState,
    settings: SubtitleSettings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (settings.pureBlackMode) {
        Text(
            text = uiState.statusMessage,
            color = Color.White.copy(alpha = 0.26f),
            fontSize = 15.sp,
            modifier = modifier
        )
        return
    }
    val gtaLogo = remember { StationMediaCatalog.loadLogoBitmap(context, "idle-gta6-logo") }
    val rockstarLogo = remember { StationMediaCatalog.loadLogoBitmap(context, "idle-rockstar-logo") }

    if (settings.showIdleClock) {
        var nowWallMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                nowWallMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
        val clockHm = remember(nowWallMs / 1000L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowWallMs))
        }
        val clockSec = remember(nowWallMs / 1000L) {
            SimpleDateFormat("ss", Locale.getDefault()).format(Date(nowWallMs))
        }
        val dateText = remember(nowWallMs / 60_000L) {
            SimpleDateFormat("MM月dd日 EEEE", Locale.CHINA).format(Date(nowWallMs))
        }
        val bars = if (uiState.audioBars.isNotEmpty()) uiState.audioBars else List(16) { 0.08f }

        Column(
            modifier = modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 精巧顶部徽标行
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (rockstarLogo != null) {
                    Image(
                        bitmap = rockstarLogo,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).alpha(0.84f)
                    )
                }
                if (gtaLogo != null) {
                    Image(
                        bitmap = gtaLogo,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(48.dp).alpha(0.88f)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // 罪城霓虹大时钟
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = clockHm,
                    style = TextStyle(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFF85C0), Color(0xFFA78BFA), Color(0xFF38BDF8))
                        ),
                        fontSize = 84.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        shadow = Shadow(color = Color(0x66FF4D8D), offset = Offset(0f, 4f), blurRadius = 18f)
                    )
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = clockSec,
                    color = Color(0xFF7DD3FC).copy(alpha = 0.72f),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }
            Text(
                text = "$dateText · VICE CITY MONITOR",
                color = Color.White.copy(alpha = 0.44f),
                fontSize = 12.5.sp,
                letterSpacing = 1.2.sp
            )

            Spacer(Modifier.height(22.dp))

            // 16 柱柔和实时音频律动频谱
            Row(
                modifier = Modifier.height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                bars.forEachIndexed { idx, v ->
                    val frac = v.coerceIn(0.08f, 1f)
                    val barColor = if (idx < bars.size / 2) Color(0xFFFF6BA3) else Color(0xFF38BDF8)
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height((6f + 28f * frac).dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor.copy(alpha = 0.30f + 0.55f * frac))
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // 本局统计胶囊
            val st = uiState.sessionStats
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatChip("台词 ${st.recognizedLines}")
                StatChip("曲目 ${st.recognizedSongs}")
                StatChip("警情 ${st.policeAlerts}")
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = when (uiState.engineState) {
                    EngineState.LOADING, EngineState.ERROR -> uiState.statusMessage
                    else -> "正在监听 ${uiState.audioSourceLabel} · 轻点屏幕调出快捷栏"
                },
                color = Color.White.copy(alpha = 0.40f),
                fontSize = 13.sp
            )
        }
        return
    }

    // 简洁 Logo 待机画面
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (rockstarLogo != null) {
                Image(
                    bitmap = rockstarLogo,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(74.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .alpha(0.88f)
                )
            }
            if (gtaLogo != null) {
                Image(
                    bitmap = gtaLogo,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(106.dp)
                        .alpha(0.90f)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = when (uiState.engineState) {
                EngineState.LOADING -> uiState.statusMessage
                EngineState.ERROR -> uiState.statusMessage
                else -> "正在监听游戏音频 · 轻点屏幕调出快捷栏"
            },
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 14.sp
        )
    }
}

@Composable
private fun StatChip(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
            .padding(horizontal = 11.dp, vertical = 4.dp)
    ) {
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 11.5.sp)
    }
}

@Composable
private fun BottomQuickDock(
    uiState: SubtitleUiState,
    settings: SubtitleSettings,
    isFrozen: Boolean,
    tunerOpen: Boolean,
    dimOpen: Boolean,
    onToggleTuner: () -> Unit,
    onToggleDim: () -> Unit,
    onToggleFreeze: () -> Unit,
    onOpenHistory: () -> Unit,
    onEnterPip: () -> Unit,
    onInteract: () -> Unit,
    onQuickUpdate: ((SubtitleSettings) -> SubtitleSettings) -> Unit,
    onOpenSettings: () -> Unit
) {
    val dotColor = when (uiState.engineState) {
        EngineState.LOCKED -> Color(0xFF34D399)
        EngineState.SWITCHING -> Color(0xFFFBBF24)
        EngineState.SEARCHING -> Color(0xFF60A5FA)
        EngineState.LOADING -> Color(0xFFA78BFA)
        EngineState.LOST -> Color(0xFF60A5FA)
        EngineState.ERROR -> Color(0xFFF87171)
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xDE10151F))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 状态点 + 来源 + 实时电平条（点击直接展开悬浮调音条）
        if (settings.showStatusPill) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (tunerOpen) Color(0x2E38BDF8) else Color.Transparent)
                    .clickable(onClick = onToggleTuner)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (uiState.isClipping) Color(0xFFEF4444) else dotColor)
                )
                Text(
                    text = uiState.statusMessage.ifBlank { "监听中" },
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 104.dp)
                )
                if (uiState.isRunning) {
                    val normLevel = ((uiState.levelDb + 75f) / 75f).coerceIn(0f, 1f)
                    val levelColor = when {
                        uiState.isClipping || uiState.levelDb > -3.0f -> Color(0xFFEF4444)
                        uiState.levelDb >= -32.0f -> Color(0xFF34D399)
                        else -> Color(0xFFFBBF24)
                    }
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(normLevel)
                                .height(5.dp)
                                .background(levelColor)
                        )
                    }
                    val totalAtten = (settings.inputAttenuationDb + uiState.autoLimiterDb).toInt()
                    val attenTag = if (totalAtten < 0) "${totalAtten}dB·" else ""
                    if (uiState.matchMs > 0f || totalAtten < 0) {
                        Text(
                            text = "$attenTag${uiState.matchMs.toInt()}ms",
                            color = Color.White.copy(alpha = 0.50f),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = "悬浮调音",
                    tint = if (tunerOpen) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.52f),
                    modifier = Modifier.size(14.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color.White.copy(alpha = 0.14f))
            )
        }

        // 字号 A- / A+
        DockIconChip(
            icon = Icons.Outlined.Remove,
            desc = "缩小字号",
            onClick = { onQuickUpdate { it.copy(fontSizeSp = (it.fontSizeSp - 2f).coerceAtLeast(16f)) } }
        )
        Text(
            text = "${settings.fontSizeSp.toInt()}",
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        DockIconChip(
            icon = Icons.Outlined.Add,
            desc = "放大字号",
            onClick = { onQuickUpdate { it.copy(fontSizeSp = (it.fontSizeSp + 2f).coerceAtMost(52f)) } }
        )

        // 中英双语切换
        DockTextChip(
            icon = Icons.Outlined.Translate,
            label = settings.languageMode.label,
            active = true,
            onClick = {
                val next = when (settings.languageMode) {
                    LanguageMode.BILINGUAL -> LanguageMode.ZH_ONLY
                    LanguageMode.ZH_ONLY -> LanguageMode.EN_ONLY
                    LanguageMode.EN_ONLY -> LanguageMode.BILINGUAL
                }
                onQuickUpdate { it.copy(languageMode = next) }
            }
        )

        // 一键冻结/恢复字幕
        DockTextChip(
            icon = if (isFrozen) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
            label = if (isFrozen) "恢复" else "冻结",
            active = isFrozen,
            onClick = onToggleFreeze
        )

        // 历史记录 & 歌单收藏抽屉
        DockTextChip(
            icon = Icons.Outlined.History,
            label = "历史",
            active = false,
            onClick = onOpenHistory
        )

        // 夜间压暗滑条
        DockIconChip(
            icon = Icons.Outlined.Brightness6,
            desc = "夜间压暗",
            active = dimOpen || settings.nightDimAlpha > 0.01f,
            onClick = onToggleDim
        )

        // 警情状态卡开关
        DockTextChip(
            icon = Icons.Outlined.Visibility,
            label = "警情卡",
            active = settings.showPoliceHudCard,
            onClick = { onQuickUpdate { it.copy(showPoliceHudCard = !it.showPoliceHudCard) } }
        )

        // 画中画小窗入口
        if (settings.enablePipMode) {
            DockIconChip(
                icon = Icons.Outlined.PictureInPictureAlt,
                desc = "画中画小窗",
                onClick = onEnterPip
            )
        }

        // 纯黑 / 台标切换
        DockTextChip(
            icon = Icons.Outlined.DarkMode,
            label = if (settings.pureBlackMode) "纯黑" else "台标",
            active = !settings.pureBlackMode,
            onClick = { onQuickUpdate { it.copy(pureBlackMode = !it.pureBlackMode) } }
        )

        // 完整设置按钮
        IconButton(
            onClick = {
                onInteract()
                onOpenSettings()
            },
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "完整设置",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun DockIconChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(31.dp)
            .clip(CircleShape)
            .background(if (active) Color(0x3338BDF8) else Color.White.copy(alpha = 0.08f))
            .border(1.dp, if (active) Color(0x6638BDF8) else Color.Transparent, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun DockTextChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) Color(0x3338BDF8) else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (active) Color(0x6638BDF8) else Color.Transparent, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.65f),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = if (active) Color.White else Color.White.copy(alpha = 0.65f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun resolvePackColor(packId: String, settings: SubtitleSettings): Color {
    if (!settings.enableTypeColors) return Color(settings.textColorArgb)
    return when (packId) {
        "radio" -> Color(0xFFFFFFFF)
        "music" -> Color(0xFFFFE082)
        "npc" -> Color(0xFF80F2C2)
        "police" -> Color(0xFF60D5FF)
        else -> Color(settings.textColorArgb)
    }
}

@Composable
private fun LyricCueItem(
    cue: SubtitleCue,
    isActive: Boolean,
    distance: Int,
    packId: String,
    settings: SubtitleSettings
) {
    val showZh = settings.languageMode == LanguageMode.BILINGUAL || settings.languageMode == LanguageMode.ZH_ONLY
    val showEn = settings.languageMode == LanguageMode.BILINGUAL || settings.languageMode == LanguageMode.EN_ONLY
    val zhLine = if (showZh) cue.zhText else ""
    val enLine = if (showEn) cue.srcText else ""
    if (zhLine.isBlank() && enLine.isBlank()) return

    val targetAlpha = when {
        isActive -> 1.0f
        distance == 1 -> 0.42f
        distance == 2 -> 0.22f
        else -> 0.12f
    }
    val animAlpha by animateFloatAsState(targetValue = targetAlpha, animationSpec = tween(220), label = "cueAlpha")
    val scale = if (isActive) 1.08f else 0.78f
    val baseColor = resolvePackColor(packId, settings)
    val speakerColor = when {
        !settings.enableTypeColors -> Color(0xFFFF85B3)
        packId == "police" -> Color(0xFF38BDF8)
        packId == "npc" -> Color(0xFF4ADE80)
        packId == "music" -> Color(0xFFFBBF24)
        else -> Color(0xFFFF85B3)
    }
    val shadow = if (isActive && settings.strokeEnabled) {
        Shadow(color = Color.Black, offset = Offset(2f, 2f), blurRadius = 6f)
    } else null
    val lhScale = settings.lineHeightScale.coerceIn(1.08f, 1.55f)
    val enScale = settings.enFontScale.coerceIn(0.55f, 1.0f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(animAlpha)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive && settings.bgOpacity > 0.01f) Color(0xFF0B0F17).copy(alpha = settings.bgOpacity * 0.55f) else Color.Transparent)
            .padding(horizontal = 20.dp, vertical = if (isActive) 10.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isActive && settings.showSpeakerTag && cue.speaker.isNotBlank()) {
            Text(
                text = StationMediaCatalog.localizedSpeaker(cue.speaker),
                color = speakerColor,
                fontSize = (settings.fontSizeSp * 0.56f).sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
        }
        if (zhLine.isNotBlank()) {
            Text(
                text = zhLine,
                style = TextStyle(
                    color = baseColor,
                    fontSize = (settings.fontSizeSp * scale).sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    shadow = shadow,
                    lineHeight = (settings.fontSizeSp * scale * lhScale).sp
                ),
                textAlign = TextAlign.Center
            )
        }
        if (enLine.isNotBlank()) {
            if (zhLine.isNotBlank()) Spacer(Modifier.height(6.dp))
            val enSp = (if (zhLine.isNotBlank()) settings.fontSizeSp * enScale else settings.fontSizeSp) * scale
            Text(
                text = enLine,
                style = TextStyle(
                    color = baseColor.copy(alpha = if (zhLine.isNotBlank()) 0.80f else 1.0f),
                    fontSize = enSp.sp,
                    fontWeight = if (isActive && zhLine.isBlank()) FontWeight.Bold else FontWeight.Normal,
                    shadow = shadow,
                    lineHeight = (enSp * (lhScale + 0.04f)).sp
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}
