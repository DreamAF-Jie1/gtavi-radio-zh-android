package com.gtaviradio.subtitles.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gtaviradio.subtitles.data.FavoriteSong
import com.gtaviradio.subtitles.data.HistoryRecord
import com.gtaviradio.subtitles.data.SessionStats
import com.gtaviradio.subtitles.data.StationMediaCatalog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 字幕历史回看抽屉 + “刚刚放的什么歌”歌单收藏本。
 */
@Composable
fun HistoryFavoritesSheet(
    history: List<HistoryRecord>,
    favorites: List<FavoriteSong>,
    stats: SessionStats,
    onClearHistory: () -> Unit,
    onToggleFavoriteFromHistory: (HistoryRecord) -> Boolean,
    onRemoveFavorite: (String) -> Unit,
    onExportFavoritesText: () -> String,
    onOpenOfflineSearch: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=本场历史 1=歌单收藏
    var filterPack by remember { mutableStateOf("") } // ""=全部
    var searchText by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(0.88f)
                    .fillMaxHeight(0.92f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF5111622))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .clickable(enabled = false) {}
            ) {
                // 顶栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF171D2B))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "字幕历史与电台歌单",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "本场已识别 ${stats.recognizedLines} 句 · ${stats.recognizedSongs} 首歌 · ${stats.policeAlerts} 条警情",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenOfflineSearch) {
                            Icon(Icons.Outlined.Search, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("离线查库", color = Color(0xFF7DD3FC), fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Close, "关闭", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // 标签切换栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TabPill(
                        icon = Icons.Outlined.History,
                        label = "本场历史 (${history.size})",
                        active = selectedTab == 0,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 0 }
                    )
                    TabPill(
                        icon = Icons.Outlined.Favorite,
                        label = "歌单收藏 (${favorites.size})",
                        active = selectedTab == 1,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = 1 }
                    )
                }

                if (selectedTab == 0) {
                    // 筛选条 + 搜索
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("" to "全部", "radio" to "电台", "music" to "音乐", "npc" to "路人", "police" to "警用").forEach { (id, name) ->
                                val act = filterPack == id
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (act) Color(0x3338BDF8) else Color.White.copy(alpha = 0.06f))
                                        .border(
                                            1.dp,
                                            if (act) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.10f),
                                            RoundedCornerShape(999.dp)
                                        )
                                        .clickable { filterPack = id }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = name,
                                        color = if (act) Color.White else Color.White.copy(alpha = 0.68f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        if (history.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Text("清空", color = Color(0xFFFF8A80), fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        placeholder = { Text("筛选本场台词 / 歌名 / 电台…", fontSize = 13.sp, color = Color.White.copy(alpha = 0.40f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(8.dp))

                    val filtered = remember(history, filterPack, searchText) {
                        val kw = searchText.trim().lowercase(Locale.ROOT)
                        history.filter { rec ->
                            (filterPack.isEmpty() || rec.packId == filterPack) &&
                                (kw.isEmpty() ||
                                    rec.zhText.lowercase(Locale.ROOT).contains(kw) ||
                                    rec.srcText.lowercase(Locale.ROOT).contains(kw) ||
                                    rec.trackTitle.lowercase(Locale.ROOT).contains(kw) ||
                                    rec.stationTitle.lowercase(Locale.ROOT).contains(kw))
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (history.isEmpty()) "暂未记录本场台词，识别到电台或警用播报后会自动留存" else "没有匹配筛选条件的历史记录",
                                color = Color.White.copy(alpha = 0.42f),
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filtered, key = { it.id }) { rec ->
                                val tagColor = packAccentColor(rec.packId)
                                val favKeys = favorites.map { it.key }.toSet()
                                val keyGuess = rec.trackTitle.trim().lowercase(Locale.ROOT)
                                    .ifEmpty { rec.stationTitle.trim().lowercase(Locale.ROOT) }
                                val isFav = keyGuess.isNotEmpty() && keyGuess in favKeys

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.045f))
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(tagColor.copy(alpha = 0.18f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(packLabelOf(rec.packId), color = tagColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        val headerMeta = buildString {
                                            if (rec.stationTitle.isNotBlank()) append(rec.stationTitle)
                                            if (rec.trackTitle.isNotBlank() && rec.trackTitle != rec.stationTitle) {
                                                if (isNotEmpty()) append(" · ")
                                                append(rec.trackTitle)
                                            }
                                            if (rec.speaker.isNotBlank()) {
                                                if (isNotEmpty()) append(" · ")
                                                append(StationMediaCatalog.localizedSpeaker(rec.speaker))
                                            }
                                        }
                                        Text(
                                            text = headerMeta.ifBlank { timeFmt.format(Date(rec.wallTimeMs)) },
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = timeFmt.format(Date(rec.wallTimeMs)),
                                            color = Color.White.copy(alpha = 0.38f),
                                            fontSize = 11.sp
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        if (rec.packId == "music" || rec.packId == "radio") {
                                            Icon(
                                                imageVector = if (isFav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                                contentDescription = "收藏曲目",
                                                tint = if (isFav) Color(0xFFFF4D8D) else Color.White.copy(alpha = 0.55f),
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clickable {
                                                        val saved = onToggleFavoriteFromHistory(rec)
                                                        Toast.makeText(
                                                            context,
                                                            if (saved) "已加入电台歌单收藏" else "已移出收藏",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "复制",
                                            tint = Color.White.copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .size(17.dp)
                                                .clickable {
                                                    val text = listOf(rec.zhText, rec.srcText).filter { it.isNotBlank() }.joinToString("\n")
                                                    clipboard.setText(AnnotatedString(text))
                                                    Toast.makeText(context, "已复制台词", Toast.LENGTH_SHORT).show()
                                                }
                                        )
                                    }
                                    if (rec.zhText.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = rec.zhText,
                                            color = Color.White.copy(alpha = 0.94f),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    if (rec.srcText.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = rec.srcText,
                                            color = Color.White.copy(alpha = 0.62f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Tab 2: 歌单收藏本
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "听歌时点台标下方的爱心即可永久收藏，重启不丢失",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp
                        )
                        if (favorites.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    val txt = onExportFavoritesText()
                                    if (txt.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(txt))
                                        Toast.makeText(context, "已复制全部 ${favorites.size} 首收藏歌单", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Text("复制整份歌单", color = Color(0xFF7DD3FC), fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (favorites.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.MusicNote, null, tint = Color(0xFFFFE082).copy(alpha = 0.45f), modifier = Modifier.size(38.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("还没有收藏歌曲", color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp)
                                Text("识别到好听的电台音乐时，点一下左侧爱心就会记在这里", color = Color.White.copy(alpha = 0.36f), fontSize = 12.sp)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(favorites, key = { it.key }) { song ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(1.dp, Color(0xFFFFE082).copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.MusicNote, null, tint = Color(0xFFFFE082), modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.trackTitle,
                                            color = Color.White,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val st = listOf(song.stationZh, song.stationEn).filter { it.isNotBlank() }.joinToString(" · ")
                                        Text(
                                            text = (if (st.isNotEmpty()) "$st · " else "") + dateFmt.format(Date(song.savedAtMs)),
                                            color = Color.White.copy(alpha = 0.56f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (song.sampleLine.isNotBlank()) {
                                            Text(
                                                text = "“${song.sampleLine}”",
                                                color = Color(0xFFFFE082).copy(alpha = 0.72f),
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "复制歌名",
                                        tint = Color(0xFF7DD3FC),
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable {
                                                clipboard.setText(AnnotatedString(song.trackTitle))
                                                Toast.makeText(context, "已复制：${song.trackTitle}", Toast.LENGTH_SHORT).show()
                                            }
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "删除收藏",
                                        tint = Color(0xFFFF8A80).copy(alpha = 0.80f),
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable { onRemoveFavorite(song.key) }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun TabPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Color(0x2E38BDF8) else Color.White.copy(alpha = 0.05f))
            .border(1.dp, if (active) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (active) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.58f), modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (active) Color.White else Color.White.copy(alpha = 0.68f),
            fontSize = 13.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

private fun packAccentColor(packId: String): Color = when (packId) {
    "music" -> Color(0xFFFFE082)
    "npc" -> Color(0xFF80F2C2)
    "police" -> Color(0xFF60D5FF)
    else -> Color(0xFFE2E8F0)
}

private fun packLabelOf(packId: String): String = when (packId) {
    "music" -> "音乐"
    "npc" -> "路人"
    "police" -> "警用"
    else -> "电台"
}
