package com.gtaviradio.subtitles.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.gtaviradio.subtitles.data.StationMediaCatalog
import com.gtaviradio.subtitles.data.SubtitleSettings

/**
 * 警用电台最近 3 条丝滑滚动播报区：
 *  - 使用 LazyColumn + animateItemPlacement 实现新句平滑推入、旧句顺滑下移过渡；
 *  - 最新第 1 句强高亮突出（高对比亮白/冰蓝 + 左侧亮警蓝竖条 + 柔和警蓝底卡 + 说话人徽章）；
 *  - 第 2、3 句历史记录降饱和度（柔和雾灰蓝）并缩小字号/透明度，一眼区分主次。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PoliceFeedOverlay(
    lines: List<PoliceFeedLine>,
    settings: SubtitleSettings,
    compactMode: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = lines.isNotEmpty(),
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(420)),
        modifier = modifier
    ) {
        val showZh = settings.languageMode == LanguageMode.BILINGUAL || settings.languageMode == LanguageMode.ZH_ONLY
        val showEn = settings.languageMode == LanguageMode.BILINGUAL || settings.languageMode == LanguageMode.EN_ONLY
        val accentBlue = Color(0xFF38BDF8)
        val newestZhColor = if (settings.enableTypeColors) Color(0xFFF3FBFF) else Color(settings.textColorArgb)
        val historyZhColor = if (settings.enableTypeColors) Color(0xFF7FA6BD) else Color(settings.textColorArgb).copy(alpha = 0.72f)
        val newestShadow = if (settings.strokeEnabled) {
            Shadow(color = Color(0xCC02101B), offset = Offset(0f, 2f), blurRadius = 10f)
        } else null

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = if (compactMode) 240.dp else 540.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 8.dp else 14.dp),
            userScrollEnabled = false
        ) {
            itemsIndexed(
                items = lines.take(3),
                key = { _, item -> item.key }
            ) { idx, line ->
                val isNewest = idx == 0
                val targetAlpha = when (idx) {
                    0 -> 1.0f
                    1 -> 0.56f
                    else -> 0.30f
                }
                val animAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = tween(280),
                    label = "policeLineAlpha"
                )
                val zhText = if (showZh) line.zhText else ""
                val enText = if (showEn) line.srcText else ""
                if (zhText.isBlank() && enText.isBlank()) return@itemsIndexed

                val zhSp = if (compactMode) {
                    if (isNewest) 18f else 13.5f
                } else {
                    when (idx) {
                        0 -> settings.fontSizeSp * 1.12f
                        1 -> settings.fontSizeSp * 0.76f
                        else -> settings.fontSizeSp * 0.64f
                    }
                }
                val enSp = if (compactMode) {
                    if (isNewest) 13f else 11f
                } else {
                    zhSp * 0.68f
                }
                val speakerLabel = StationMediaCatalog.localizedSpeaker(line.speaker)

                if (isNewest) {
                    // 最新一句：左侧亮警蓝竖条 + 柔和警蓝半透明高亮卡 + 亮白大字
                    Row(
                        modifier = Modifier
                            .animateItemPlacement(tween(300))
                            .fillMaxWidth()
                            .alpha(animAlpha)
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xC4081421))
                            .border(1.dp, accentBlue.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .fillMaxHeight()
                                .background(accentBlue)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = if (compactMode) 14.dp else 20.dp, vertical = if (compactMode) 10.dp else 14.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accentBlue)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = if (speakerLabel.isNotEmpty()) "警用 · $speakerLabel" else "警用无线电 · 最新",
                                    color = accentBlue,
                                    fontSize = if (compactMode) 12.sp else 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            if (zhText.isNotBlank()) {
                                Text(
                                    text = zhText,
                                    style = TextStyle(
                                        color = newestZhColor,
                                        fontSize = zhSp.sp,
                                        fontWeight = FontWeight.Bold,
                                        shadow = newestShadow,
                                        lineHeight = (zhSp * 1.26f).sp
                                    ),
                                    maxLines = if (compactMode) 2 else 4,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Start
                                )
                            }
                            if (enText.isNotBlank()) {
                                if (zhText.isNotBlank()) Spacer(Modifier.height(3.dp))
                                Text(
                                    text = enText,
                                    style = TextStyle(
                                        color = Color(0xFFB5E3FA),
                                        fontSize = enSp.sp,
                                        fontWeight = FontWeight.Normal,
                                        shadow = newestShadow,
                                        lineHeight = (enSp * 1.24f).sp
                                    ),
                                    maxLines = if (compactMode) 2 else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Start
                                )
                            }
                        }
                    }
                } else {
                    // 历史旧句：柔和雾灰蓝 + 无边框轻排，拉开清晰层次
                    Column(
                        modifier = Modifier
                            .animateItemPlacement(tween(300))
                            .fillMaxWidth()
                            .alpha(animAlpha)
                            .padding(horizontal = if (compactMode) 16.dp else 22.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        if (zhText.isNotBlank()) {
                            Text(
                                text = zhText,
                                style = TextStyle(
                                    color = historyZhColor,
                                    fontSize = zhSp.sp,
                                    fontWeight = FontWeight.Normal,
                                    lineHeight = (zhSp * 1.24f).sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Start
                            )
                        }
                        if (enText.isNotBlank()) {
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = enText,
                                style = TextStyle(
                                    color = historyZhColor.copy(alpha = 0.78f),
                                    fontSize = enSp.sp,
                                    fontWeight = FontWeight.Normal,
                                    lineHeight = (enSp * 1.2f).sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Start
                            )
                        }
                    }
                }
            }
        }
    }
}
