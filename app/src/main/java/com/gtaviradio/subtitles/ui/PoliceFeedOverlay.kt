package com.gtaviradio.subtitles.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gtaviradio.subtitles.audio.PoliceFeedLine
import com.gtaviradio.subtitles.data.LanguageMode
import com.gtaviradio.subtitles.data.SubtitleSettings

/**
 * 警用电台最近 3 条滚动播报区：
 *   - 最新一条在最上方高亮，旧条依次顺移变淡；
 *   - 每条各自按「警用字幕最短停留时长」独立倒计时，到期自动移除；
 *   - 无主字幕时：居中大字展示（遵循设置字号）；
 *   - 与电台/音乐/NPC 同时存在时：自动收窄到左上角，避开右上角警情状态卡与居中主字幕。
 */
@Composable
fun PoliceFeedOverlay(
    lines: List<PoliceFeedLine>,
    settings: SubtitleSettings,
    compactCorner: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = lines.isNotEmpty(),
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(450)),
        modifier = modifier
    ) {
        val showZh = settings.languageMode == LanguageMode.BILINGUAL || settings.languageMode == LanguageMode.ZH_ONLY
        val showEn = settings.languageMode == LanguageMode.BILINGUAL || settings.languageMode == LanguageMode.EN_ONLY
        val baseColor = if (settings.enableTypeColors) Color(0xFF60D5FF) else Color(settings.textColorArgb)
        val speakerColor = if (settings.enableTypeColors) Color(0xFF38BDF8) else Color(0xFFFF85B3)
        val shadow = if (settings.strokeEnabled) {
            Shadow(color = Color.Black, offset = Offset(2f, 2f), blurRadius = 6f)
        } else null

        Column(
            modifier = if (compactCorner) {
                Modifier
                    .widthIn(min = 240.dp, max = 480.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xB805080A))
                    .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = settings.horizontalMarginDp.dp)
            },
            verticalArrangement = Arrangement.spacedBy(if (compactCorner) 8.dp else 14.dp),
            horizontalAlignment = if (compactCorner) Alignment.Start else Alignment.CenterHorizontally
        ) {
            lines.take(3).forEachIndexed { idx, line ->
                val isNewest = idx == 0
                val itemAlpha = when (idx) {
                    0 -> 1.0f
                    1 -> 0.62f
                    else -> 0.36f
                }
                val zhText = if (showZh) line.zhText else ""
                val enText = if (showEn) line.srcText else ""
                if (zhText.isBlank() && enText.isBlank()) return@forEachIndexed

                val zhSp = if (compactCorner) {
                    if (isNewest) 17f else 14f
                } else {
                    val scale = when (idx) {
                        0 -> 1.06f
                        1 -> 0.84f
                        else -> 0.72f
                    }
                    settings.fontSizeSp * scale
                }
                val enSp = if (compactCorner) {
                    if (isNewest) 13f else 11.5f
                } else {
                    zhSp * 0.72f
                }
                val speakerLabel = localizedPoliceSpeaker(line.speaker)
                val align = if (compactCorner) TextAlign.Start else TextAlign.Center

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(itemAlpha)
                        .then(
                            if (!compactCorner && isNewest && settings.bgOpacity > 0.01f) {
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF121212).copy(alpha = settings.bgOpacity * 0.5f))
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            } else {
                                Modifier
                            }
                        ),
                    horizontalAlignment = if (compactCorner) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    if (speakerLabel.isNotEmpty() && (isNewest || compactCorner)) {
                        Text(
                            text = "警用 · $speakerLabel",
                            color = speakerColor,
                            fontSize = if (compactCorner) 11.5.sp else (settings.fontSizeSp * 0.54f).sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = align
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    if (zhText.isNotBlank()) {
                        Text(
                            text = zhText,
                            style = TextStyle(
                                color = baseColor,
                                fontSize = zhSp.sp,
                                fontWeight = if (isNewest) FontWeight.Bold else FontWeight.Normal,
                                shadow = if (isNewest) shadow else null,
                                lineHeight = (zhSp * 1.26f).sp
                            ),
                            maxLines = if (compactCorner) 2 else 4,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = align
                        )
                    }
                    if (enText.isNotBlank()) {
                        if (zhText.isNotBlank()) Spacer(Modifier.height(2.dp))
                        Text(
                            text = enText,
                            style = TextStyle(
                                color = baseColor.copy(alpha = if (zhText.isNotBlank()) 0.78f else 1.0f),
                                fontSize = enSp.sp,
                                fontWeight = if (isNewest && zhText.isBlank()) FontWeight.Bold else FontWeight.Normal,
                                shadow = if (isNewest) shadow else null,
                                lineHeight = (enSp * 1.24f).sp
                            ),
                            maxLines = if (compactCorner) 2 else 3,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = align
                        )
                    }
                }
            }
        }
    }
}

private fun localizedPoliceSpeaker(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return ""
    val lower = text.lowercase()
    return when {
        "heli" in lower || "air unit" in lower || "chopper" in lower || "aviation" in lower -> "空中"
        "central" in lower || "dispatch" in lower || "control" in lower || "operator" in lower -> "调度"
        "supervisor" in lower || "chief" in lower -> "主管"
        "unit" in lower || "officer" in lower || "patrol" in lower || "deputy" in lower || "trooper" in lower -> "警员"
        text.any { it.code in 0x4E00..0x9FFF } -> text
        else -> ""
    }
}
