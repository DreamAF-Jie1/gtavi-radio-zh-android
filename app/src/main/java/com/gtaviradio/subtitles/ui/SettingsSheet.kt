package com.gtaviradio.subtitles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gtaviradio.subtitles.audio.SubtitleUiState
import com.gtaviradio.subtitles.data.ImportProgress
import com.gtaviradio.subtitles.data.LanguageMode
import com.gtaviradio.subtitles.data.MicPolicyOption
import com.gtaviradio.subtitles.data.ResourcePackInfo
import com.gtaviradio.subtitles.data.ScenePreset
import com.gtaviradio.subtitles.data.SensitivityLevel
import com.gtaviradio.subtitles.data.SubtitleSettings
import kotlin.math.roundToInt

private val PRESET_COLORS = listOf(
    0xFFFFFFFFL, // 纯白
    0xFFFFE082L, // 暖金
    0xFF80DEEAL, // 冰蓝
    0xFFA5D6A7L, // 薄荷
    0xFFFF80ABL  // 罪恶粉
)

sealed interface PoliceImportState {
    data object Idle : PoliceImportState
    data class Importing(val progress: ImportProgress) : PoliceImportState
    data class Error(val message: String) : PoliceImportState
}

private enum class SettingsTab(val title: String, val icon: ImageVector) {
    DISPLAY("显示与 HUD", Icons.Outlined.Subtitles),
    AUDIO("识别与音频", Icons.Outlined.GraphicEq),
    PACKS("资源库与热更", Icons.Outlined.Folder),
    DIAG("诊断与工具", Icons.Outlined.BugReport)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    settings: SubtitleSettings,
    uiState: SubtitleUiState,
    packs: List<ResourcePackInfo>,
    policeImportState: PoliceImportState,
    packUpdateStatus: String,
    packUpdateBusy: Boolean,
    isCalibratingNoise: Boolean = false,
    onImportPoliceZip: () -> Unit,
    onRemovePolicePack: () -> Unit,
    onImportHotUpdate: () -> Unit,
    onOpenDebugPanel: () -> Unit,
    onOpenLanOutput: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onOpenOfflineSearch: () -> Unit = {},
    onCalibrateNoiseFloor: () -> Unit = {},
    onDumpAudioClip: () -> Unit = {},
    onUpdate: ((SubtitleSettings) -> SubtitleSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = SettingsTab.entries

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val isWide = maxWidth >= 680.dp

            Column(
                modifier = Modifier
                    .widthIn(max = 880.dp)
                    .fillMaxWidth(if (isWide) 0.92f else 0.98f)
                    .fillMaxHeight(if (isWide) 0.88f else 0.92f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF2121620))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .clickable(enabled = false) {}
            ) {
                // 顶部标题栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF171C28))
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GTA6 字幕副屏设置",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val inputHint = if (uiState.isExternalWiredInput) {
                            "当前：有线输入（已自动防削顶 ≤ 1.0x）"
                        } else {
                            "当前：${uiState.audioSourceLabel} · ${uiState.hardwareSummaryBadge.ifBlank { "就绪" }}"
                        }
                        Text(
                            text = inputHint,
                            color = if (uiState.isExternalWiredInput) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("完成", color = Color(0xFF38BDF8), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))

                if (isWide) {
                    // ================= 平板横屏双栏排版 =================
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .width(196.dp)
                                .fillMaxHeight()
                                .background(Color(0xFF0E121A))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tabs.forEachIndexed { idx, tab ->
                                val active = selectedTab == idx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (active) Color(0x2E38BDF8) else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (active) Color(0x6638BDF8) else Color.Transparent,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { selectedTab = idx }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.title,
                                        tint = if (active) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.60f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = tab.title,
                                        color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                                        fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.08f)))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 22.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SettingsTabBody(
                                tab = tabs[selectedTab],
                                settings = settings,
                                uiState = uiState,
                                packs = packs,
                                policeImportState = policeImportState,
                                packUpdateStatus = packUpdateStatus,
                                packUpdateBusy = packUpdateBusy,
                                isCalibratingNoise = isCalibratingNoise,
                                onImportPoliceZip = onImportPoliceZip,
                                onRemovePolicePack = onRemovePolicePack,
                                onImportHotUpdate = onImportHotUpdate,
                                onOpenDebugPanel = onOpenDebugPanel,
                                onOpenLanOutput = onOpenLanOutput,
                                onOpenHistory = onOpenHistory,
                                onOpenOfflineSearch = onOpenOfflineSearch,
                                onCalibrateNoiseFloor = onCalibrateNoiseFloor,
                                onDumpAudioClip = onDumpAudioClip,
                                onUpdate = onUpdate
                            )
                        }
                    }
                } else {
                    // ================= 窄屏/竖屏顶部 Tab 兼容排版 =================
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0E121A))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tabs.forEachIndexed { idx, tab ->
                            val active = selectedTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color(0x2E38BDF8) else Color.White.copy(alpha = 0.05f))
                                    .clickable { selectedTab = idx }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.title,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.65f),
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SettingsTabBody(
                            tab = tabs[selectedTab],
                            settings = settings,
                            uiState = uiState,
                            packs = packs,
                            policeImportState = policeImportState,
                            packUpdateStatus = packUpdateStatus,
                            packUpdateBusy = packUpdateBusy,
                            isCalibratingNoise = isCalibratingNoise,
                            onImportPoliceZip = onImportPoliceZip,
                            onRemovePolicePack = onRemovePolicePack,
                            onImportHotUpdate = onImportHotUpdate,
                            onOpenDebugPanel = onOpenDebugPanel,
                            onOpenLanOutput = onOpenLanOutput,
                            onOpenHistory = onOpenHistory,
                            onOpenOfflineSearch = onOpenOfflineSearch,
                            onCalibrateNoiseFloor = onCalibrateNoiseFloor,
                            onDumpAudioClip = onDumpAudioClip,
                            onUpdate = onUpdate
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsTabBody(
    tab: SettingsTab,
    settings: SubtitleSettings,
    uiState: SubtitleUiState,
    packs: List<ResourcePackInfo>,
    policeImportState: PoliceImportState,
    packUpdateStatus: String,
    packUpdateBusy: Boolean,
    isCalibratingNoise: Boolean,
    onImportPoliceZip: () -> Unit,
    onRemovePolicePack: () -> Unit,
    onImportHotUpdate: () -> Unit,
    onOpenDebugPanel: () -> Unit,
    onOpenLanOutput: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenOfflineSearch: () -> Unit,
    onCalibrateNoiseFloor: () -> Unit,
    onDumpAudioClip: () -> Unit,
    onUpdate: ((SubtitleSettings) -> SubtitleSettings) -> Unit
) {
    val policeInstalled = packs.any { it.id == "police" }
    when (tab) {
        SettingsTab.DISPLAY -> {
            // 场景模式一键预设
            SettingsCard("场景模式一键预设") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScenePreset.entries.forEach { preset ->
                        OutlinedButton(
                            onClick = { onUpdate { it.applyPreset(preset, policeInstalled) } }
                        ) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(preset.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(preset.desc, color = Color.White.copy(alpha = 0.56f), fontSize = 10.5.sp)
                            }
                        }
                    }
                }
            }

            // 实时字幕预览卡片
            SettingsCard("实时预览") {
                val previewSize = settings.fontSizeSp.coerceIn(16f, 44f)
                val previewColor = if (settings.enableTypeColors) Color.White else Color(settings.textColorArgb)
                val shadow = if (settings.strokeEnabled) {
                    Shadow(color = Color.Black, offset = Offset(2f, 2f), blurRadius = 6f)
                } else null
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (settings.pureBlackMode) Color.Black else Color(0xFF0A1020))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (settings.languageMode != LanguageMode.EN_ONLY) {
                        Text(
                            text = "这颗星球上没人能拦得住我们。",
                            style = TextStyle(
                                color = previewColor,
                                fontSize = previewSize.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = shadow
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (settings.languageMode != LanguageMode.ZH_ONLY) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Nobody on this planet can stop us.",
                            style = TextStyle(
                                color = previewColor.copy(alpha = 0.78f),
                                fontSize = (previewSize * 0.68f).sp,
                                shadow = shadow
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // 语言与画面模式
            SettingsCard("字幕语言与外观") {
                SegmentedBar(
                    options = LanguageMode.entries.map { it.label },
                    selectedIndex = LanguageMode.entries.indexOf(settings.languageMode),
                    onSelect = { idx -> onUpdate { it.copy(languageMode = LanguageMode.entries[idx]) } }
                )
                Spacer(Modifier.height(10.dp))
                SliderRow(
                    label = "字体大小",
                    valueText = "${settings.fontSizeSp.roundToInt()} sp",
                    value = settings.fontSizeSp,
                    range = 16f..52f,
                    onChange = { v -> onUpdate { it.copy(fontSizeSp = v) } }
                )
                SliderRow(
                    label = "英文字号比例",
                    valueText = "${(settings.enFontScale * 100).roundToInt()}%",
                    value = settings.enFontScale,
                    range = 0.55f..1.0f,
                    onChange = { v -> onUpdate { it.copy(enFontScale = (v * 20f).roundToInt() / 20f) } }
                )
                SliderRow(
                    label = "行距倍率",
                    valueText = String.format("%.2fx", settings.lineHeightScale),
                    value = settings.lineHeightScale,
                    range = 1.08f..1.55f,
                    onChange = { v -> onUpdate { it.copy(lineHeightScale = (v * 20f).roundToInt() / 20f) } }
                )
                SliderRow(
                    label = "夜间防眩光压暗",
                    valueText = "${(settings.nightDimAlpha * 100).roundToInt()}%",
                    value = settings.nightDimAlpha,
                    range = 0f..0.70f,
                    onChange = { v -> onUpdate { it.copy(nightDimAlpha = v) } }
                )
                SliderRow(
                    label = "字幕底框透明度",
                    valueText = "${(settings.bgOpacity * 100).roundToInt()}%",
                    value = settings.bgOpacity,
                    range = 0f..0.95f,
                    onChange = { v -> onUpdate { it.copy(bgOpacity = v) } }
                )
                SliderRow(
                    label = "左右留白边距",
                    valueText = "${settings.horizontalMarginDp.roundToInt()} dp",
                    value = settings.horizontalMarginDp,
                    range = 16f..140f,
                    onChange = { v -> onUpdate { it.copy(horizontalMarginDp = v) } }
                )
                ToggleRow(
                    label = "显示说话人标签（DJ / 调度员 / 角色名）",
                    checked = settings.showSpeakerTag,
                    onCheckedChange = { c -> onUpdate { it.copy(showSpeakerTag = c) } }
                )
                ToggleRow(
                    label = "待机罪城霓虹时钟 + 音频律动频谱",
                    checked = settings.showIdleClock,
                    onCheckedChange = { c -> onUpdate { it.copy(showIdleClock = c) } }
                )
                ToggleRow(
                    label = "防烧屏保护（每分钟微幅像素漂移）",
                    checked = settings.burnInProtection,
                    onCheckedChange = { c -> onUpdate { it.copy(burnInProtection = c) } }
                )
                ToggleRow(
                    label = "纯黑极简模式（关闭台标与渐变底光）",
                    checked = settings.pureBlackMode,
                    onCheckedChange = { c -> onUpdate { it.copy(pureBlackMode = c) } }
                )
                ToggleRow(
                    label = "文字描边阴影",
                    checked = settings.strokeEnabled,
                    onCheckedChange = { c -> onUpdate { it.copy(strokeEnabled = c) } }
                )
                ToggleRow(
                    label = "按类型区分字幕颜色",
                    checked = settings.enableTypeColors,
                    onCheckedChange = { c -> onUpdate { it.copy(enableTypeColors = c) } }
                )
                if (settings.enableTypeColors) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ColorLegendBadge(Color(0xFFFFFFFF), "电台")
                        ColorLegendBadge(Color(0xFFFFE082), "音乐")
                        ColorLegendBadge(Color(0xFF80F2C2), "路人")
                        ColorLegendBadge(Color(0xFF60D5FF), "警用")
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PRESET_COLORS.forEach { argb ->
                            val selected = settings.textColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    )
                                    .clickable { onUpdate { it.copy(textColorArgb = argb) } }
                            )
                        }
                    }
                }
            }

            // 警用 HUD 与滚屏停留
            SettingsCard("警用电台与状态卡 HUD") {
                ToggleRow(
                    label = "显示警情状态卡 HUD（采集卡同款）",
                    checked = settings.showPoliceHudCard,
                    onCheckedChange = { c -> onUpdate { it.copy(showPoliceHudCard = c) } }
                )
                if (settings.showPoliceHudCard) {
                    Spacer(Modifier.height(6.dp))
                    Text("状态卡停靠位置", color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    SegmentedBar(
                        options = listOf("左上角（推荐）", "右上角"),
                        selectedIndex = if (settings.hudPositionLeft) 0 else 1,
                        onSelect = { idx -> onUpdate { it.copy(hudPositionLeft = idx == 0) } }
                    )
                    Spacer(Modifier.height(8.dp))
                    SliderRow(
                        label = "警情状态卡保留时长（路障/支援独立消失）",
                        valueText = "${settings.hudCardRetentionSec.roundToInt()} 秒",
                        value = settings.hudCardRetentionSec,
                        range = 60f..300f,
                        onChange = { v -> onUpdate { it.copy(hudCardRetentionSec = (v / 15f).roundToInt() * 15f) } }
                    )
                }
                SliderRow(
                    label = "警用播报保留时长（最近 3 条独立计时）",
                    valueText = if (settings.policeMinHoldSec <= 0.1f) "关闭" else "${settings.policeMinHoldSec.roundToInt()} 秒",
                    value = settings.policeMinHoldSec,
                    range = 0f..30f,
                    onChange = { v -> onUpdate { it.copy(policeMinHoldSec = v.roundToInt().toFloat()) } }
                )
                ToggleRow(
                    label = "底部快捷栏显示状态与电平条",
                    checked = settings.showStatusPill,
                    onCheckedChange = { c -> onUpdate { it.copy(showStatusPill = c) } }
                )
            }

            SettingsCard("鸿蒙平板多任务（前台保活与画中画）") {
                ToggleRow(
                    label = "后台音频保活（切出查攻略不中断监听）",
                    checked = settings.enableBgService,
                    onCheckedChange = { c -> onUpdate { it.copy(enableBgService = c) } }
                )
                ToggleRow(
                    label = "原生画中画小窗（按 Home 或点小窗自动悬浮）",
                    checked = settings.enablePipMode,
                    onCheckedChange = { c -> onUpdate { it.copy(enablePipMode = c) } }
                )
            }
        }

        SettingsTab.AUDIO -> {
            SettingsCard("引擎档位（单路 / 双路）") {
                SegmentedBar(
                    options = listOf("稳定（1 会话）", "双路（2 会话，实验）"),
                    selectedIndex = if (settings.engineDualSession) 1 else 0,
                    onSelect = { idx -> onUpdate { it.copy(engineDualSession = idx == 1) } }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (settings.engineDualSession) {
                        "双路模式：会话 A 专盯电台/音乐，会话 B 专盯警用/路人；两路声音叠在一起时可同时锁定（建议配合「增强均衡」避免发热节流）。"
                    } else {
                        "稳定模式：单会话装全部库并已透传 BG Holder，最省电稳定；播警用时背景电台仍可同屏续走。"
                    },
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            SettingsCard("识别灵敏度与进阶微调") {
                SegmentedBar(
                    options = SensitivityLevel.entries.map { it.label },
                    selectedIndex = SensitivityLevel.entries.indexOf(settings.sensitivityLevel),
                    onSelect = { idx -> onUpdate { it.copy(sensitivityLevel = SensitivityLevel.entries[idx]) } }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "有线直连信号干净，推荐「增强均衡」或「标准省电」，可避免 4 核节流降级（L2）导致的警用漏句。",
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    label = "手动微调参数（进阶）",
                    checked = settings.useCustomTuning,
                    onCheckedChange = { c -> onUpdate { it.copy(useCustomTuning = c) } }
                )
                if (settings.useCustomTuning) {
                    SliderRow(
                        label = "命中票数下限",
                        valueText = "${settings.customMinVotes} 票",
                        value = settings.customMinVotes.toFloat(),
                        range = 3f..15f,
                        onChange = { v -> onUpdate { it.copy(customMinVotes = v.roundToInt()) } }
                    )
                    SliderRow(
                        label = "领先判定余量",
                        valueText = String.format("%.2f", settings.customMargin),
                        value = settings.customMargin,
                        range = 1.10f..2.20f,
                        onChange = { v -> onUpdate { it.copy(customMargin = (v * 20f).roundToInt() / 20f) } }
                    )
                    SliderRow(
                        label = "引擎步进间隔",
                        valueText = "${settings.customStepMs} ms",
                        value = settings.customStepMs.toFloat(),
                        range = 250f..900f,
                        onChange = { v -> onUpdate { it.copy(customStepMs = (v / 50f).roundToInt() * 50) } }
                    )
                }
            }

            SettingsCard("输入 dB 压限与衰减（防削顶核心模块）") {
                val lvl = uiState.levelDb
                val (lvlLabel, lvlColor) = when {
                    lvl > -3.0f -> "偏高/易削顶（${String.format("%.1f", lvl)} dBFS）" to Color(0xFFF87171)
                    lvl >= -32.0f -> "黄金甜点区（${String.format("%.1f", lvl)} dBFS）" to Color(0xFF4ADE80)
                    else -> "偏小/静音（${String.format("%.1f", lvl)} dBFS）" to Color(0xFFFBBF24)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("实时输入电平", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                    Text(lvlLabel, color = lvlColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                ToggleRow(
                    label = "自动压限稳幅（高于 -14 dB 自动往下压至 -20 dB）",
                    checked = settings.autoLevelLimiter,
                    onCheckedChange = { c -> onUpdate { it.copy(autoLevelLimiter = c) } }
                )
                if (settings.autoLevelLimiter && uiState.autoLimiterDb < -0.5f) {
                    Text(
                        text = "当前自动压限生效中：${String.format("%.1f", uiState.autoLimiterDb)} dB",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                SliderRow(
                    label = "手动输入衰减 (Input Pad)",
                    valueText = "${settings.inputAttenuationDb.roundToInt()} dB",
                    value = settings.inputAttenuationDb,
                    range = -48f..0f,
                    onChange = { v -> onUpdate { it.copy(inputAttenuationDb = v.roundToInt().toFloat()) } }
                )
                Text(
                    text = "注：可从软件数字域最高下压 -48 dB（叠加自动压限总衰减可达 -54 dB，即 0.002x）；若前端模拟输出已在进 USB 声卡前被硬件 ADC 削平，建议在线上串一个无源 3.5mm 音量旋钮。",
                    color = Color.White.copy(alpha = 0.54f),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }

            SettingsCard("音频输入与增益") {
                if (uiState.isExternalWiredInput) {
                    Text(
                        text = "已检测到外接有线/USB 输入：优先 32-bit 浮点采集且基础增益上限已锁定 ≤ 1.0x。",
                        color = Color(0xFF4ADE80),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                SliderRow(
                    label = "输入软件增益",
                    valueText = "${String.format("%.2f", settings.micGain)}x",
                    value = settings.micGain,
                    range = 0.05f..6.0f,
                    onChange = { v -> onUpdate { it.copy(micGain = (v * 20f).roundToInt() / 20f) } }
                )
                SliderRow(
                    label = "静音门限",
                    valueText = "${settings.silenceDb.roundToInt()} dBFS",
                    value = settings.silenceDb,
                    range = -85f..-35f,
                    onChange = { v -> onUpdate { it.copy(silenceDb = v) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onCalibrateNoiseFloor, enabled = !isCalibratingNoise) {
                        Text(
                            if (isCalibratingNoise) "正在采样环境底噪（3秒）…" else "3 秒底噪一键校准门限",
                            color = Color(0xFF7DD3FC),
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(onClick = onDumpAudioClip) {
                        Text("抓取最近 10 秒排障音频", color = Color(0xFFFBBF24), fontSize = 12.sp)
                    }
                }
                SliderRow(
                    label = "时间轴微调偏移",
                    valueText = "${settings.syncOffsetMs} ms",
                    value = settings.syncOffsetMs.toFloat(),
                    range = -2000f..2000f,
                    onChange = { v -> onUpdate { it.copy(syncOffsetMs = (v / 50f).roundToInt() * 50) } }
                )
                Spacer(Modifier.height(4.dp))
                Text("备用内置麦克风阵列策略", color = Color.White.copy(alpha = 0.70f), fontSize = 12.5.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MicPolicyOption.entries.forEach { pol ->
                        FilterChip(
                            selected = settings.micPolicy == pol,
                            onClick = { onUpdate { it.copy(micPolicy = pol) } },
                            label = { Text(pol.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        SettingsTab.PACKS -> {
            SettingsCard("已安装字幕资源库") {
                if (packs.isEmpty()) {
                    Text("尚未加载资源库…", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                } else {
                    packs.forEach { pack ->
                        val checked = when (pack.id) {
                            "radio" -> settings.enableRadio
                            "music" -> settings.enableMusic
                            "npc" -> settings.enableNpc
                            "police" -> settings.enablePolice
                            else -> false
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (checked) Color(0x2638BDF8) else Color.White.copy(alpha = 0.04f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pack.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${pack.tracks} 轨 · ${pack.cues} 句" +
                                        if (pack.edition.isNotBlank()) " · ${pack.edition.take(18)}" else "",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = checked,
                                onCheckedChange = { c ->
                                    when (pack.id) {
                                        "radio" -> onUpdate { it.copy(enableRadio = c) }
                                        "music" -> onUpdate { it.copy(enableMusic = c) }
                                        "npc" -> onUpdate { it.copy(enableNpc = c) }
                                        "police" -> onUpdate { it.copy(enablePolice = c) }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            SettingsCard("警用电台扩展包 (police_pack.zip)") {
                val policeInstalled = packs.any { it.id == "police" }
                when (policeImportState) {
                    is PoliceImportState.Importing -> {
                        val p = policeImportState.progress
                        val ratio = if (p.totalBytes > 0) (p.bytesWritten.toFloat() / p.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                        val doneMb = p.bytesWritten / (1024 * 1024)
                        val totalMb = p.totalBytes / (1024 * 1024)
                        Text("正在导入警用电台扩展包…", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        Text("${p.currentFile} · $doneMb / $totalMb MB", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                    }
                    is PoliceImportState.Error -> {
                        Text("导入失败：${policeImportState.message}", color = Color(0xFFFF8A80), fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onImportPoliceZip,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Text("重新选择 police_pack.zip")
                        }
                    }
                    PoliceImportState.Idle -> {
                        if (policeInstalled) {
                            Text("已导入警用电台扩展包，可直接覆盖导入新版 zip（如 v1.2.0-tpl）补全音轨。", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onImportPoliceZip) {
                                    Text("覆盖更新 police_pack.zip", color = Color.White)
                                }
                                OutlinedButton(onClick = onRemovePolicePack) {
                                    Text("删除扩展包", color = Color(0xFFFF8A80))
                                }
                            }
                        } else {
                            Text("支持从平板本地选择 police_pack.zip（约 1.9 GB）流式导入。", color = Color.White.copy(alpha = 0.70f), fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = onImportPoliceZip,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                            ) {
                                Text("选择并导入 police_pack.zip")
                            }
                        }
                    }
                }
            }

            SettingsCard("字幕包 / 警情库热更新（免重装 APK）") {
                Text(
                    text = "以后上游更新字幕或警情库时，直接选新的 base_packs.zip、字幕增量 zip 或 police-hud-pack.sqlite 即可热替换生效。",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onImportHotUpdate,
                        enabled = !packUpdateBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                    ) {
                        Text(if (packUpdateBusy) "正在热更新…" else "导入字幕 / 警情更新包")
                    }
                    Text(
                        text = if (uiState.hudPackReady) "警情 HUD 库：已就绪" else "警情 HUD 库：未加载",
                        color = if (uiState.hudPackReady) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                        fontSize = 12.sp
                    )
                }
                if (packUpdateStatus.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = packUpdateStatus,
                        color = Color(0xFF7DD3FC),
                        fontSize = 12.sp
                    )
                }
            }
        }

        SettingsTab.DIAG -> {
            SettingsCard("历史记录、歌单与离线查库") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenHistory,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                    ) {
                        Text("历史与收藏歌单")
                    }
                    OutlinedButton(onClick = onOpenOfflineSearch) {
                        Text("离线检索本地字幕库", color = Color(0xFF7DD3FC))
                    }
                }
            }

            SettingsCard("引擎与音频实时诊断") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("开发者调试面板", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = "电平 ${String.format("%.1f", uiState.levelDb)} dBFS · 耗时 ${uiState.matchMs.toInt()} ms · ${if (uiState.effectiveDualSession) "双路 2 会话" else "稳定单会话"}",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = onOpenDebugPanel,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("打开诊断")
                    }
                }
            }

            SettingsCard("局域网字幕输出") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val lanActive = settings.lanWebServerEnabled || settings.lanSubtitleAddress != null
                        Text(
                            text = if (lanActive) "局域网输出（已启用）" else "局域网字幕转发 / 网页副屏",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "可将本机识别出的字幕推送到局域网电视或浏览器",
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(onClick = onOpenLanOutput) {
                        Text("配置", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1A202E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = title,
            color = Color(0xFF7DD3FC),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        content()
    }
}

@Composable
private fun SegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E131D))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Color(0xFF28354B) else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ColorLegendBadge(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = Color.White.copy(alpha = 0.88f), fontSize = 13.5.sp)
            Text(valueText, color = Color(0xFF7DD3FC), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.90f),
            fontSize = 13.5.sp,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
