package com.gtaviradio.subtitles.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gtaviradio.subtitles.data.PoliceHudSnapshot
import kotlinx.coroutines.delay

/**
 * 1:1 复刻 Veyra 采集卡版「实时警情状态卡 HUD」：
 *   - 底板：#05080A 半透明深色圆角卡片
 *   - 边框：常规 28% 白细边，警戒/武器威胁时柔和红边 (#ED2939)
 *   - 顶部：[眼睛图标] 主标题（如「末次：报告目视」）  相对时间（如「1分钟前」）
 *   - 位置：[定位图标] 最后位置                        地点
 *   - 外观：[衣物图标] 警方掌握的外观                  [可能携带武器] 边框徽章
 *   - 分栏：左栏（嫌犯特征） | 竖线 | 右栏（未归属衣物）
 *   - 附加：载具 / 部署点 / 支援单位（有数据时自动显示）
 */
@Composable
fun PoliceHudCard(
    snapshot: PoliceHudSnapshot?,
    visible: Boolean,
    onClearHud: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(snapshot?.updatedAtElapsedMs, visible) {
        if (visible && snapshot != null) {
            while (true) {
                nowMs = SystemClock.elapsedRealtime()
                delay(500L)
            }
        }
    }

    // 高危事件（路障/持武/空中单位）触发 2 秒柔和余光边缘微闪
    var pulseBright by remember { mutableStateOf(false) }
    LaunchedEffect(snapshot?.alertPulseToken) {
        val tok = snapshot?.alertPulseToken ?: 0L
        if (tok > 0L) {
            repeat(3) {
                pulseBright = true
                delay(320L)
                pulseBright = false
                delay(300L)
            }
        }
    }
    val pulseFactor by animateFloatAsState(
        targetValue = if (pulseBright) 1f else 0f,
        animationSpec = tween(260),
        label = "hudAlertPulse"
    )

    AnimatedVisibility(
        visible = visible && snapshot != null && snapshot.hasContent,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(520)),
        modifier = modifier
    ) {
        val snap = snapshot ?: return@AnimatedVisibility
        val isLost = snap.visualState == "lost" || snap.visualState == "visual_lost"
        val plateBg = Color(0xCC05080A)
        val dividerColor = Color.White.copy(alpha = 0.14f)
        val baseStroke = when {
            snap.isAlert -> Color(0xFFED2939).copy(alpha = 0.56f)
            isLost -> Color(0xFF999999).copy(alpha = 0.45f)
            else -> Color.White.copy(alpha = 0.30f)
        }
        val strokeColor = if (pulseFactor > 0.01f) {
            Color(0xFFFF3B4E).copy(alpha = (0.56f + 0.42f * pulseFactor).coerceAtMost(0.98f))
        } else baseStroke
        val borderWidth = if (pulseFactor > 0.05f) 2.dp else 1.dp
        val cardProgress = if (snap.cardDurationMs > 0L && snap.cardExpireAtMs > 0L) {
            ((snap.cardExpireAtMs - nowMs).toFloat() / snap.cardDurationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val bannerProgress = if (snap.bannerAlert.isNotEmpty() && snap.bannerDurationMs > 0L && snap.bannerExpireAtMs > 0L) {
            ((snap.bannerExpireAtMs - nowMs).toFloat() / snap.bannerDurationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val secondaryInk = Color(0xFFC4C4C4)
        val mutedInk = Color(0xFFB5B9C0)
        val clothingHighlight = Color(0xFFD9CFAE)

        val ageText = formatRelativeAge(nowMs - snap.updatedAtElapsedMs)
        val showAppearanceHeader = snap.appearanceParts.isNotEmpty() ||
            snap.rightColumnClothing.isNotEmpty() ||
            snap.threatLabel.isNotEmpty() ||
            snap.suspectsLabel.isNotEmpty() ||
            snap.names.isNotEmpty()
        val hasLeft = snap.suspectBody.isNotEmpty() || snap.names.isNotEmpty() || snap.suspectsLabel.isNotEmpty()
        val hasRight = snap.rightColumnClothing.isNotEmpty()
        val extras = buildList {
            if (snap.vehicle.isNotEmpty()) add("载具" to snap.vehicle)
            if (snap.destination.isNotEmpty()) add("部署点" to snap.destination)
            if (snap.units.isNotEmpty()) {
                val unitText = snap.units.joinToString(" / ") {
                    if (it.stage.isNotEmpty()) "${it.unit} ${it.stage}" else it.unit
                }
                add("支援" to unitText)
            }
        }
        val hasMainSection = snap.location.isNotEmpty() || showAppearanceHeader || hasLeft || hasRight
        val hasBodyContent = hasMainSection || extras.isNotEmpty() || snap.bannerAlert.isNotEmpty()

        Column(
            modifier = Modifier
                .widthIn(min = 268.dp, max = 368.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(plateBg)
                .border(borderWidth, strokeColor, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // 顶部行：眼睛图标 + 主标题 + 更新时间 + 一键消星清卡
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isLost) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = if (isLost) Color(0xFF999999) else Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = snap.headline,
                    color = if (isLost) Color(0xFFD0D0D0) else Color.White,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = ageText,
                    color = mutedInk,
                    fontSize = 11.5.sp,
                    maxLines = 1
                )
                if (onClearHud != null) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable(onClick = onClearHud),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "一键消星清卡",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            // 细分隔线（仅下方有任意内容时才显示）
            if (hasBodyContent) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(dividerColor)
                )
            }

            // 位置行：定位图标 + 最后位置 + 地点（与上下眼睛/衣物图标左对齐成一线）
            if (snap.location.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = mutedInk,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "最后位置",
                        color = mutedInk,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = snap.location,
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 外观标题 + 武器威胁框选徽章
            if (showAppearanceHeader) {
                Spacer(Modifier.height(9.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Checkroom,
                        contentDescription = null,
                        tint = secondaryInk,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "警方掌握的外观",
                        color = secondaryInk,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (snap.threatLabel.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0x66771818))
                                .border(1.dp, Color(0xFFED2939).copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = snap.threatLabel,
                                color = Color.White.copy(alpha = 0.95f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 左右两栏：嫌犯外观特征 | 竖线 | 未归属衣物
            if (hasLeft || hasRight) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.Top
                ) {
                    if (hasLeft) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = if (hasRight) 10.dp else 0.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = snap.suspectTitle,
                                color = mutedInk,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = snap.suspectBody.ifEmpty { "特征待确认" },
                                color = Color.White.copy(alpha = 0.94f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    if (hasLeft && hasRight) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(dividerColor)
                        )
                    }

                    if (hasRight) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = if (hasLeft) 10.dp else 0.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "未归属",
                                color = mutedInk,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(2.dp))
                            snap.rightColumnClothing.take(3).forEachIndexed { idx, item ->
                                Text(
                                    text = item,
                                    color = if (idx == 0) clothingHighlight else Color.White.copy(alpha = 0.92f),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // 附加行：载具 / 部署点 / 支援单位（按需展示）
            if (extras.isNotEmpty()) {
                if (hasMainSection) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(dividerColor)
                    )
                }
                Spacer(Modifier.height(6.dp))
                extras.forEach { (k, v) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = k,
                            color = mutedInk,
                            fontSize = 12.sp,
                            modifier = Modifier.width(48.dp)
                        )
                        Text(
                            text = v,
                            color = secondaryInk,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 采集卡同款底部独立红底警报横幅（如「▲ 路障已设置」，独立 30 秒到期后单独淡出收起）
            AnimatedVisibility(
                visible = snap.bannerAlert.isNotEmpty(),
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(420))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xC89B1C24))
                            .border(1.dp, Color(0xFFED2939).copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = snap.bannerAlert,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (bannerProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(Color.Black.copy(alpha = 0.25f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(bannerProgress)
                                        .height(2.dp)
                                        .background(Color(0xFFFFB4B8))
                                )
                            }
                        }
                    }
                }
            }

            // 整卡剩余留屏倒计时细进度线
            if (cardProgress > 0f) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(cardProgress)
                            .height(2.dp)
                            .background(
                                if (snap.isAlert) Color(0xFFED2939).copy(alpha = 0.72f)
                                else Color(0xFF38BDF8).copy(alpha = 0.65f)
                            )
                    )
                }
            }
        }
    }
}

private fun formatRelativeAge(elapsedMs: Long): String {
    val sec = (elapsedMs / 1000L).coerceAtLeast(0L)
    return when {
        sec < 10L -> "刚刚"
        sec < 60L -> "${sec}秒前"
        else -> "${sec / 60L}分钟前"
    }
}
