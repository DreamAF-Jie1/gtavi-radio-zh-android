package com.gtaviradio.subtitles.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlin.math.abs

@Composable
fun SubtitleScreen(
    uiState: SubtitleUiState,
    settings: SubtitleSettings,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onQuickUpdate: ((SubtitleSettings) -> SubtitleSettings) -> Unit
) {
    val context = LocalContext.current

    // 底部快捷栏：无操作 3.5 秒自动隐藏（不占用屏幕顶部，警情卡片永远自然贴边）
    var dockVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(interactionTick) {
        dockVisible = true
        delay(3500L)
        dockVisible = false
    }

    val showPoliceFeed = settings.policeMinHoldSec > 0.1f && uiState.policeFeed.isNotEmpty()
    val showMainList = uiState.cues.isNotEmpty() && !(showPoliceFeed && uiState.packId == "police")
    val hasPoliceHud = settings.showPoliceHudCard && uiState.policeHud != null && uiState.policeHud.hasContent

    // 当前活跃的视觉台标/警徽信息
    val effectivePackId = when {
        showMainList -> uiState.packId
        showPoliceFeed || hasPoliceHud -> "police"
        else -> uiState.packId
    }
    val stationVisual = remember(
        effectivePackId,
        uiState.stationEn,
        uiState.stationZh,
        uiState.trackTitle,
        uiState.policeAgency
    ) {
        if (effectivePackId.isEmpty()) null
        else StationMediaCatalog.resolveStationVisual(
            context = context,
            packId = effectivePackId,
            stationEn = uiState.stationEn,
            stationZh = uiState.stationZh,
            trackTitle = uiState.trackTitle,
            policeAgency = uiState.policeAgency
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

        LaunchedEffect(isDragging, listState.isScrollInProgress) {
            if (!isDragging && !listState.isScrollInProgress && userTouchedScroll) {
                delay(1000L)
                userTouchedScroll = false
                val target = uiState.activeCueIndex.coerceAtLeast(0)
                if (target < uiState.cues.size) {
                    listState.animateScrollToItem(target)
                }
            }
        }

        LaunchedEffect(uiState.trackN, uiState.activeCueIndex) {
            if (!userTouchedScroll && uiState.cues.isNotEmpty()) {
                val target = uiState.activeCueIndex.coerceAtLeast(0)
                if (target < uiState.cues.size) {
                    listState.animateScrollToItem(target)
                }
            }
        }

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
                // 左侧视觉列（默认左上贴边警情状态卡 + 剩余区域垂直居中高清台标/警徽）
                if (showLeftPanel || (hudOnLeft && hasPoliceHud)) {
                    Column(
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Top,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (hudOnLeft && hasPoliceHud) {
                            PoliceHudCard(
                                snapshot = uiState.policeHud,
                                visible = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(20.dp))
                        }
                        if (!settings.pureBlackMode && stationVisual != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                StationBadgePanel(
                                    visual = stationVisual,
                                    packId = effectivePackId,
                                    compact = hudOnLeft && hasPoliceHud
                                )
                            }
                        }
                    }
                }

                // 主内容区（电台/歌词/NPC 滚动 + 警用最近 3 条丝滑滚屏 + 待机画面）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when {
                        showMainList && showPoliceFeed -> {
                            // 双路/双域同屏：上方紧凑警用 3 条滚屏 + 下方电台/歌词主字幕
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PoliceFeedOverlay(
                                    lines = uiState.policeFeed,
                                    settings = settings,
                                    compactMode = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    MainSubtitleList(
                                        listState = listState,
                                        uiState = uiState,
                                        settings = settings,
                                        verticalPadding = screenHeight * 0.22f
                                    )
                                }
                            }
                        }
                        showMainList -> {
                            MainSubtitleList(
                                listState = listState,
                                uiState = uiState,
                                settings = settings,
                                verticalPadding = screenHeight * 0.36f
                            )
                        }
                        showPoliceFeed -> {
                            PoliceFeedOverlay(
                                lines = uiState.policeFeed,
                                settings = settings,
                                compactMode = false,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .fillMaxWidth()
                            )
                        }
                        else -> {
                            IdleSplashPanel(
                                uiState = uiState,
                                pureBlackMode = settings.pureBlackMode,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }

                // 若用户在设置里把警情卡切到右侧，则自然贴右上角（不悬空！）
                if (!hudOnLeft && hasPoliceHud) {
                    Column(
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Top,
                        horizontalAlignment = Alignment.End
                    ) {
                        PoliceHudCard(
                            snapshot = uiState.policeHud,
                            visible = true,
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
                        snapshot = uiState.policeHud,
                        visible = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        showMainList && showPoliceFeed -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                PoliceFeedOverlay(
                                    lines = uiState.policeFeed,
                                    settings = settings,
                                    compactMode = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    MainSubtitleList(
                                        listState = listState,
                                        uiState = uiState,
                                        settings = settings,
                                        verticalPadding = screenHeight * 0.20f
                                    )
                                }
                            }
                        }
                        showMainList -> {
                            MainSubtitleList(
                                listState = listState,
                                uiState = uiState,
                                settings = settings,
                                verticalPadding = screenHeight * 0.34f
                            )
                        }
                        showPoliceFeed -> {
                            PoliceFeedOverlay(
                                lines = uiState.policeFeed,
                                settings = settings,
                                compactMode = false,
                                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                            )
                        }
                        else -> {
                            IdleSplashPanel(
                                uiState = uiState,
                                pureBlackMode = settings.pureBlackMode,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
            }
        }

        // ================= 底部自动淡出悬浮快捷控制栏（彻底解放顶部空间） =================
        AnimatedVisibility(
            visible = dockVisible || !hasMicPermission,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 2 },
            exit = fadeOut(tween(420)) + slideOutVertically(tween(320)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp, start = 20.dp, end = 20.dp)
        ) {
            BottomQuickDock(
                uiState = uiState,
                settings = settings,
                onInteract = { interactionTick++ },
                onQuickUpdate = { transform ->
                    interactionTick++
                    onQuickUpdate(transform)
                },
                onOpenSettings = {
                    interactionTick++
                    onOpenSettings()
                }
            )
        }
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
    compact: Boolean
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
            // 统一磨砂圆角大图标兜底（路人对话 / 无归属歌曲 / 未知电台，杜绝左侧光秃秃跳动）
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
    }
}

@Composable
private fun IdleSplashPanel(
    uiState: SubtitleUiState,
    pureBlackMode: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (pureBlackMode) {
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
private fun BottomQuickDock(
    uiState: SubtitleUiState,
    settings: SubtitleSettings,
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
            .background(Color(0xD910151F))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 状态点 + 来源 + 实时电平条
        if (settings.showStatusPill) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = uiState.statusMessage.ifBlank { "监听中" },
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 124.dp)
            )
            if (uiState.isRunning) {
                val normLevel = ((uiState.levelDb + 75f) / 75f).coerceIn(0f, 1f)
                val levelColor = when {
                    uiState.levelDb > -3.0f -> Color(0xFFEF4444)  // 接近/已削顶：红
                    uiState.levelDb >= -32.0f -> Color(0xFF34D399) // 黄金甜点区：绿
                    else -> Color(0xFFFBBF24)                     // 偏小：黄
                }
                Box(
                    modifier = Modifier
                        .width(42.dp)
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
                val attenTag = if (totalAtten < 0) "${totalAtten}dB · " else ""
                if (uiState.matchMs > 0f || totalAtten < 0) {
                    val modeTag = if (uiState.effectiveDualSession) "双路 · " else ""
                    Text(
                        text = "$modeTag$attenTag${uiState.matchMs.toInt()}ms",
                        color = Color.White.copy(alpha = 0.52f),
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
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

        // 中英双语 / 仅中文 / 仅原文循环切换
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

        // 警情状态卡 HUD 一键开关
        DockTextChip(
            icon = Icons.Outlined.Visibility,
            label = "警情卡",
            active = settings.showPoliceHudCard,
            onClick = { onQuickUpdate { it.copy(showPoliceHudCard = !it.showPoliceHudCard) } }
        )

        // 纯黑极简 / 台标氛围一键切换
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
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "完整设置",
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun DockIconChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = desc, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(17.dp))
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun resolvePackColor(packId: String, settings: SubtitleSettings): Color {
    if (!settings.enableTypeColors) return Color(settings.textColorArgb)
    return when (packId) {
        "radio" -> Color(0xFFFFFFFF)  // 纯白：电台播客
        "music" -> Color(0xFFFFE082)  // 暖金黄：音乐歌词
        "npc" -> Color(0xFF80F2C2)    // 薄荷绿：NPC 对话
        "police" -> Color(0xFF60D5FF) // 警蓝：警用电台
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(animAlpha)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive && settings.bgOpacity > 0.01f) Color(0xFF0B0F17).copy(alpha = settings.bgOpacity * 0.55f) else Color.Transparent)
            .padding(horizontal = 20.dp, vertical = if (isActive) 10.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isActive && cue.speaker.isNotBlank()) {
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
                    lineHeight = (settings.fontSizeSp * scale * 1.28f).sp
                ),
                textAlign = TextAlign.Center
            )
        }
        if (enLine.isNotBlank()) {
            if (zhLine.isNotBlank()) Spacer(Modifier.height(6.dp))
            val enSp = (if (zhLine.isNotBlank()) settings.fontSizeSp * 0.72f else settings.fontSizeSp) * scale
            Text(
                text = enLine,
                style = TextStyle(
                    color = baseColor.copy(alpha = if (zhLine.isNotBlank()) 0.80f else 1.0f),
                    fontSize = enSp.sp,
                    fontWeight = if (isActive && zhLine.isBlank()) FontWeight.Bold else FontWeight.Normal,
                    shadow = shadow,
                    lineHeight = (enSp * 1.32f).sp
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}
