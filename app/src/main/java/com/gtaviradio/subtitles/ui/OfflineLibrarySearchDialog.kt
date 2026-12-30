package com.gtaviradio.subtitles.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.gtaviradio.subtitles.data.OfflineLibrarySearcher
import com.gtaviradio.subtitles.data.OfflineSearchHit
import kotlinx.coroutines.delay

/**
 * 离线字幕库内置检索器：
 * 直接查询平板本地 radio / music / npc / police SQLite 库，
 * 随时确认某句台词在不在库里、或者离线浏览电台歌单。
 */
@Composable
fun OfflineLibrarySearchDialog(
    searcher: OfflineLibrarySearcher,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var packFilter by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<OfflineSearchHit>>(emptyList()) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(query, packFilter) {
        val q = query.trim()
        if (q.length < 2) {
            hits = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(280L)
        hits = searcher.search(q, packFilter, limit = 80)
        searching = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.60f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.88f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF5111622))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .clickable(enabled = false) {}
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF171D2B))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("离线字幕库检索器", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "直接检索本地 SQLite（电台 / 音乐 / 路人 / 警用），秒验台词是否收录",
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 12.sp
                        )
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Color(0xFF7DD3FC)) },
                        placeholder = { Text("输入至少 2 个字的中文、英文词句、歌名或电台名…", fontSize = 13.sp, color = Color.White.copy(alpha = 0.42f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(null to "全部库", "radio" to "电台", "music" to "音乐", "npc" to "路人", "police" to "警用").forEach { (id, label) ->
                            val act = packFilter == id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (act) Color(0x3338BDF8) else Color.White.copy(alpha = 0.06f))
                                    .border(1.dp, if (act) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                                    .clickable { packFilter = id }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(label, color = if (act) Color.White else Color.White.copy(alpha = 0.68f), fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (query.trim().length >= 2 && !searching) {
                            Text("命中 ${hits.size} 条", color = Color(0xFF7DD3FC), fontSize = 12.sp)
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        searching -> {
                            CircularProgressIndicator(
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        query.trim().length < 2 -> {
                            Text(
                                text = "例：输入 “roadblock”、“路障”、“Flash FM” 或任意歌词/警用台词片段",
                                color = Color.White.copy(alpha = 0.42f),
                                fontSize = 13.sp,
                                modifier = Modifier.align(Alignment.Center).padding(24.dp)
                            )
                        }
                        hits.isEmpty() -> {
                            Text(
                                text = "本地 4 套字幕库中未找到 “${query.trim()}”（大概率尚未收录或拼写不同）",
                                color = Color(0xFFFBBF24),
                                fontSize = 13.sp,
                                modifier = Modifier.align(Alignment.Center).padding(24.dp)
                            )
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(hits) { _, hit ->
                                    val c = when (hit.packId) {
                                        "music" -> Color(0xFFFFE082)
                                        "npc" -> Color(0xFF80F2C2)
                                        "police" -> Color(0xFF60D5FF)
                                        else -> Color(0xFFE2E8F0)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.045f))
                                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(c.copy(alpha = 0.18f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(hit.packLabel, color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            val meta = listOf(hit.station, hit.trackTitle, hit.speaker)
                                                .filter { it.isNotBlank() }
                                                .distinct()
                                                .joinToString(" · ")
                                            Text(
                                                text = meta,
                                                color = Color.White.copy(alpha = 0.62f),
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = "复制",
                                                tint = Color.White.copy(alpha = 0.55f),
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clickable {
                                                        val txt = listOf(hit.zhText, hit.srcText).filter { it.isNotBlank() }.joinToString("\n")
                                                        clipboard.setText(AnnotatedString(txt))
                                                        Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                                                    }
                                            )
                                        }
                                        if (hit.zhText.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(hit.zhText, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        }
                                        if (hit.srcText.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(hit.srcText, color = Color.White.copy(alpha = 0.64f), fontSize = 12.sp)
                                        }
                                    }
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
